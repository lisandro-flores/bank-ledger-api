package com.lisandroflores.bankledger;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class BankLedgerIntegrationTest {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ObjectMapper objectMapper;

	@Test
	void executesEndToEndAccountDepositTransferIdempotencyAndErrorFlows() throws Exception {
		// 1. Create two MXN accounts and one USD account
		String sourceId = createAccount("Alice Mendoza", "MXN", "1000.00");
		String targetId = createAccount("Bob Ramirez", "MXN", "200.00");
		String usdId = createAccount("Charlie Vega", "USD", "500.00");

		// 2. Deposit into source account
		mockMvc.perform(post("/api/v1/accounts/{id}/deposits", sourceId)
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "idempotencyKey": "int-dep-001",
								  "amount": 250.50,
								  "description": "Bonus deposit"
								}
								"""))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.type").value("DEPOSIT"))
				.andExpect(jsonPath("$.amount").value(250.50));

		// 3. Execute atomic transfer
		String transferPayload = """
				{
				  "idempotencyKey": "int-tx-001",
				  "sourceAccountId": "%s",
				  "targetAccountId": "%s",
				  "amount": 300.50,
				  "description": "Monthly rent"
				}
				""".formatted(sourceId, targetId);

		MvcResult firstTransfer = mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content(transferPayload))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.type").value("TRANSFER"))
				.andExpect(jsonPath("$.amount").value(300.50))
				.andReturn();

		String txId = objectMapper.readTree(firstTransfer.getResponse().getContentAsString()).get("id").asText();

		// 4. Replay same transfer with same idempotencyKey -> returns exact same tx ID, no double debit
		mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content(transferPayload))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.id").value(txId));

		// Verify final balances: source = 1000 + 250.50 - 300.50 = 950.00; target = 200 + 300.50 = 500.50
		mockMvc.perform(get("/api/v1/accounts/{id}", sourceId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(950.00));
		mockMvc.perform(get("/api/v1/accounts/{id}", targetId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.balance").value(500.50));

		// 5. Reusing idempotency key with different amount -> 409 Conflict
		mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "idempotencyKey": "int-tx-001",
								  "sourceAccountId": "%s",
								  "targetAccountId": "%s",
								  "amount": 999.00,
								  "description": "Tampered replay"
								}
								""".formatted(sourceId, targetId)))
				.andExpect(status().isConflict());

		// 6. Insufficient funds -> 409 Conflict
		mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "idempotencyKey": "int-tx-overdraft",
								  "sourceAccountId": "%s",
								  "targetAccountId": "%s",
								  "amount": 5000.00,
								  "description": "Overdraft attempt"
								}
								""".formatted(sourceId, targetId)))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409));

		// 7. Currency mismatch -> 400 Bad Request
		mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "idempotencyKey": "int-tx-fx",
								  "sourceAccountId": "%s",
								  "targetAccountId": "%s",
								  "amount": 10.00,
								  "description": "FX mismatch"
								}
								""".formatted(sourceId, usdId)))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("Currency mismatch")));

		// 8. Freeze account and verify subsequent transfer is rejected (400)
		mockMvc.perform(patch("/api/v1/accounts/{id}/freeze", sourceId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("FROZEN"));

		mockMvc.perform(post("/api/v1/transfers")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "idempotencyKey": "int-tx-frozen",
								  "sourceAccountId": "%s",
								  "targetAccountId": "%s",
								  "amount": 10.00,
								  "description": "Frozen account"
								}
								""".formatted(sourceId, targetId)))
				.andExpect(status().isBadRequest());

		// 9. Paginated account list & transaction history
		mockMvc.perform(get("/api/v1/accounts?page=0&size=10"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.content.length()").value(org.hamcrest.Matchers.greaterThanOrEqualTo(3)));

		mockMvc.perform(get("/api/v1/accounts/{id}/transactions?page=0&size=10", sourceId))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2));
	}

	@Test
	void returnsStructuredErrorResponsesForValidationAndNotFoundAndMalformedInputs() throws Exception {
		// Bean validation error -> 400 with fieldErrors
		mockMvc.perform(post("/api/v1/accounts")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "ownerName": "",
								  "currency": "INVALID",
								  "initialBalance": -5.00
								}
								"""))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.fieldErrors.ownerName").exists())
				.andExpect(jsonPath("$.fieldErrors.currency").exists())
				.andExpect(jsonPath("$.fieldErrors.initialBalance").exists());

		// Unknown account -> 404
		mockMvc.perform(get("/api/v1/accounts/{id}", UUID.randomUUID()))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.status").value(404));

		// Malformed UUID -> 400
		mockMvc.perform(get("/api/v1/accounts/not-a-uuid"))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400));

		// Actuator health -> 200 UP
		mockMvc.perform(get("/actuator/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("UP"));
	}

	private String createAccount(String ownerName, String currency, String initialBalance) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/v1/accounts")
						.contentType(MediaType.APPLICATION_JSON)
						.content("""
								{
								  "ownerName": "%s",
								  "currency": "%s",
								  "initialBalance": %s
								}
								""".formatted(ownerName, currency, initialBalance)))
				.andExpect(status().isCreated())
				.andReturn();

		JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
		String id = json.get("id").asText();
		assertThat(id).isNotBlank();
		return id;
	}
}
