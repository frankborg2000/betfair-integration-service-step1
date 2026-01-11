I am now proceeding to Step N: Implementing {{METHOD_NAME}}.

Below are the current versions of my files from the previous step.  
(Here, I will paste the full content of the following files exactly as they exist on my machine):

1. BetFairIntegrationServiceImpl.java  
2. BetFairIntegrationServiceIT.java  
3. BetfairController.java  
4. pom.xml  
5. Any DTOs already created that are relevant  
6. BetfairProperties, RestTemplate config, etc. (if needed)

----------------------------------------------------------------------
PLEASE UPDATE THE PROJECT AS FOLLOWS:
----------------------------------------------------------------------

### 1. Implement BetFairIntegrationServiceImpl.{{METHOD_NAME}}(...)

Requirements:

- Implement the real JSON-RPC call to Betfair's API:

    - JSON-RPC method: "{{BETFAIR_JSON_RPC_METHOD_NAME}}"
    - Base URL: {{BETFAIR_BASE_URL}}
      (for example:
       - Account: https://api.betfair.com/exchange/account/json-rpc/v1
       - Betting: https://api.betfair.com/exchange/betting/json-rpc/v1)

- Use HTTP POST with required headers:
    - X-Application: {app-key}              (from BetfairProperties)
    - X-Authentication: {sessionToken}      (method argument)
    - Content-Type: application/json

- Build the JSON-RPC payload with:
    - "jsonrpc": "2.0"
    - "method": "{{BETFAIR_JSON_RPC_METHOD_NAME}}"
    - "params": { ... appropriate params based on the contract and Betfair docs ... }
    - "id": some request id (e.g. 1)

- Use one or more DTOs for internal serialization/deserialization.

- Convert internal DTO(s) → correct contract type(s):
    - For example:
      - com.example.betfair.BetFairIntegrationService.{{CONTRACT_RETURN_TYPE}}
      - or List<{{CONTRACT_RETURN_TYPE}}> etc, depending on the interface method.

- IMPORTANT:
    - Do NOT modify the contract interface.
    - Do NOT add any new classes or types inside the interface file.
    - Only create or modify DTO classes under package: com.betfair.integration.dto

- The service implementation MUST:
    - Log outbound requests and responses at DEBUG level (mask or avoid logging sensitive values).
    - Throw BetfairApiException on any HTTP error, JSON-RPC error, or unexpected response.

----------------------------------------------------------------------

### 2. Add or update DTOs

- Add or update the following DTO(s) under `com.betfair.integration.dto`:

    - {{DTO_NAME_1}}
    - {{DTO_NAME_2}} (if needed)
    - etc.

- DTO fields must match the structure of the JSON-RPC result for "{{BETFAIR_JSON_RPC_METHOD_NAME}}".
  For example, for {{METHOD_NAME}} you might need fields:
    - {{DTO_FIELD_1}}
    - {{DTO_FIELD_2}}
    - ...

- Requirements for DTOs:
    - Java 11 compatible (no `record` keyword).
    - Use Lombok (`@Data`) or explicit getters/setters.
    - DTOs are INTERNAL ONLY and must NOT appear in any controller method signatures or other public APIs.

----------------------------------------------------------------------

### 3. Update BetfairController

- Add or update the endpoint corresponding to {{METHOD_NAME}}:

    - HTTP method: {{HTTP_METHOD}}  (e.g. GET or POST)
    - Path: {{ENDPOINT_PATH}}       (e.g. /api/betfair/country, /api/betfair/markets, etc.)

- The controller method must:
    - Read the session token from header `X-Session-Token` (if required).
    - Accept any path parameters or query parameters required by the interface and Betfair API.
    - Call the corresponding service method:
        - service.{{METHOD_NAME}}(...)
    - Return the appropriate contract type(s) defined in the interface:
        - e.g. {{CONTRACT_RETURN_TYPE}} or List<{{CONTRACT_RETURN_TYPE}}>

- Controllers must NOT expose DTOs in their signatures or responses.

----------------------------------------------------------------------

### 4. Update Integration Test (BetFairIntegrationServiceIT)

- Extend the existing integration test class to:

    - Use the same login step to obtain a session token.
    - Call service.{{METHOD_NAME}}(...) with realistic parameters.
    - Assert that the returned object(s) are non-null and structurally reasonable
      (e.g., list not empty, certain fields not null, etc.), based on what Betfair typically returns.

- The test MUST call the **real Betfair API** as long as:

    - betfair.app-key
    - betfair.username
    - betfair.password

  are configured with non-placeholder values in application.properties or test properties.

- If any of those values are missing or start with CHANGE_ME, the tests should fail fast with a clear message
  instead of attempting real API calls.

- NOTE: Do NOT call placeBet in integration tests (unless you explicitly want to in a dedicated step, and only with safeguards).

----------------------------------------------------------------------

### 5. Apply all existing project rules

- Strict separation between DTOs and contract types:
    - Contract types live in com.example.betfair.BetFairIntegrationService.
    - DTOs live in com.betfair.integration.dto.
- Controllers **only** return contract types (never DTOs).
- Service implementation uses DTOs internally and maps DTO → contract types when returning.
- The BetFairIntegrationService interface file must NOT be modified.
- The existing RestTemplate bean must be used for outbound HTTP calls.
- Any upstream failure must result in a BetfairApiException being thrown.

----------------------------------------------------------------------

### 6. Output format

Return the **updated full content** of ALL modified files.

Do NOT provide diffs — provide the entire file contents for:

- BetFairIntegrationServiceImpl.java
- BetFairIntegrationServiceIT.java
- BetfairController.java
- Any new or updated DTO class files
- Any required pom.xml or config updates (ONLY if changes are needed)

Do not re-return files that were not modified.

----------------------------------------------------------------------
END OF INSTRUCTIONS FOR STEP N
----------------------------------------------------------------------
