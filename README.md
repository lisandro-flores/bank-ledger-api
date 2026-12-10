# Bank Ledger API — Java 17 & Spring Boot

[![CI](https://github.com/lisandro-flores/bank-ledger-api/actions/workflows/ci.yml/badge.svg)](https://github.com/lisandro-flores/bank-ledger-api/actions/workflows/ci.yml)
![Java 17](https://img.shields.io/badge/Java-17-orange?logo=openjdk)
![Spring Boot 4.0](https://img.shields.io/badge/Spring%20Boot-4.0-6DB33F?logo=springboot)
![JaCoCo Gate](https://img.shields.io/badge/JaCoCo%20Gate-%E2%89%A580%25-brightgreen)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

API REST transaccional para gestión de cuentas bancarias, depósitos y transferencias con libro contable inmutable (*ledger*), diseñada con arquitectura por capas, control de concurrencia sin *deadlocks*, idempotencia y calidad verificada con JUnit 5, Mockito y JaCoCo.

## Stack técnico

- **Lenguaje y Framework:** Java 17 (LTS) · Spring Boot 4.0 · Maven Wrapper (`./mvnw`)
- **Persistencia:** Spring Data JPA (Hibernate) · PostgreSQL 16 (y H2 en modo compatibilidad PostgreSQL para pruebas y ejecución rápida local)
- **Validación y Errores:** Jakarta Bean Validation (`@Valid`) · `@RestControllerAdvice`
- **Calidad y Pruebas:** JUnit 5 · Mockito · MockMvc · AssertJ · JaCoCo (umbral mínimo 80% de cobertura de líneas)
- **DevOps:** Docker (build multi-etapa) · Docker Compose · GitHub Actions · SonarCloud

## Arquitectura y decisiones de ingeniería

```text
controller (REST + @Valid + DTOs)
   └── service (@Transactional + reglas de negocio + idempotencia + orden de bloqueo)
          ├── domain (Account, LedgerTransaction, encapsulamiento de débito/crédito)
          └── repository (Spring Data JPA + PESSIMISTIC_WRITE)
```

1. **Precisión monetaria (`BigDecimal`):** Todos los montos se almacenan como `DECIMAL(19,2)` y se normalizan con escala `2` y `RoundingMode.HALF_EVEN` para evitar errores de punto flotante (`double`/`float`).
2. **Prevención de *deadlocks* en transferencias concurrentes:** Antes de adquirir bloqueos `PESSIMISTIC_WRITE` (`SELECT ... FOR UPDATE`), `TransferService` ordena ambos `UUID` de forma determinista (`sourceId.compareTo(targetId)`). Así dos transferencias opuestas simultáneas (`A → B` y `B → A`) adquieren locks en el mismo orden.
3. **Idempotencia en depósitos y transferencias:** Cada operación requiere un `idempotencyKey` único en base de datos. Un reintento con el mismo payload devuelve la transacción original sin duplicar cargos; reutilizar la llave con monto o cuentas distintas responde `409 Conflict`.
4. **DTOs inmutables (`record`) y separación de entidades:** Las entidades `@Entity` nunca se exponen directamente en los controladores.
5. **Trazabilidad inmutable:** `LedgerTransaction` solo ofrece métodos de fábrica (`deposit`, `transfer`) y columnas `updatable = false`.

## Endpoints principales

| Método | Ruta | Descripción | Códigos HTTP |
|---|---|---|---|
| `POST` | `/api/v1/accounts` | Crear cuenta bancaria | `201`, `400` |
| `GET` | `/api/v1/accounts` | Listar cuentas (paginado `page`, `size`) | `200` |
| `GET` | `/api/v1/accounts/{id}` | Consultar cuenta por UUID | `200`, `404` |
| `POST` | `/api/v1/accounts/{id}/deposits` | Depósito idempotente en cuenta | `201`, `400`, `404`, `409` |
| `GET` | `/api/v1/accounts/{id}/transactions` | Historial paginado de movimientos | `200`, `404` |
| `PATCH` | `/api/v1/accounts/{id}/freeze` | Congelar cuenta (bloquea débitos/créditos) | `200`, `404` |
| `POST` | `/api/v1/transfers` | Transferencia atómica entre cuentas | `201`, `400`, `404`, `409` |
| `GET` | `/actuator/health` | Health check del servicio | `200` |

## Cómo ejecutar

### 1. Pruebas unitarias, integración y cobertura JaCoCo

```bash
./mvnw verify
```

El reporte HTML de cobertura se genera en `target/site/jacoco/index.html` y el XML para SonarCloud en `target/site/jacoco/jacoco.xml`.

### 2. Con Docker Compose (PostgreSQL 16 + API)

```bash
docker compose up --build
```

### 3. Modo local rápido sin Docker (perfil H2 en memoria)

```bash
./mvnw spring-boot:run -Dspring-boot.run.profiles=h2
```

### Ejemplo rápido con `curl`

```bash
# Crear cuenta origen
curl -s -X POST http://localhost:8080/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerName":"Alice Mendoza","currency":"MXN","initialBalance":1000.00}'

# Crear cuenta destino
curl -s -X POST http://localhost:8080/api/v1/accounts \
  -H "Content-Type: application/json" \
  -d '{"ownerName":"Bob Ramirez","currency":"MXN","initialBalance":200.00}'

# Transferencia atómica idempotente (reemplaza los UUIDs)
curl -s -X POST http://localhost:8080/api/v1/transfers \
  -H "Content-Type: application/json" \
  -d '{
    "idempotencyKey": "tx-demo-001",
    "sourceAccountId": "<UUID_ORIGEN>",
    "targetAccountId": "<UUID_DESTINO>",
    "amount": 150.00,
    "description": "Pago de prueba"
  }'
```

## Conexión con SonarCloud *(opcional — pendiente de `SONAR_TOKEN`)*

El workflow de CI ya incluye el paso de análisis estático y está preparado para ejecutarse en cuanto se configure el token:

1. Inicia sesión en [sonarcloud.io](https://sonarcloud.io/) con GitHub, importa `lisandro-flores/bank-ledger-api` y desactiva *Automatic Analysis* (para usar CI-based analysis con cobertura JaCoCo).
2. Copia el token generado y agrégalo en GitHub → **Settings → Secrets and variables → Actions → New repository secret** con nombre `SONAR_TOKEN`.
3. En el siguiente push a `main`, GitHub Actions ejecutará `./mvnw verify` y enviará el análisis + cobertura JaCoCo a SonarCloud automáticamente (mientras `SONAR_TOKEN` no esté definido, el paso se omite sin fallar el CI).
