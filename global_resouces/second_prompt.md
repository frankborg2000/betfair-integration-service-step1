I am now proceeding to Step 2: Implementing getBalance.

Below are the current versions of my files from Step 1.  
(Here, I will paste the full content of the following files exactly as they exist on my machine):

1. BetFairIntegrationServiceImpl.java  
2. BetFairIntegrationServiceIT.java  
3. BetfairController.java  
4. pom.xml  
5. Any DTOs already created  
6. BetfairProperties, RestTemplate config, etc. (if needed)

----------------------------------------------------------------------
PLEASE UPDATE THE PROJECT AS FOLLOWS:
----------------------------------------------------------------------

### 1. Implement BetFairIntegrationServiceImpl.getBalance()

Requirements:

- Implement the real JSON-RPC call to Betfair's **Account API** method:
    - method: "getAccountFunds"
    - base URL: https://api.betfair.com/exchange/account/json-rpc/v1

- Use HTTP POST with required headers:
    - X-Application: {app-key}              (from BetfairProperties)
    - X-Authentication: {sessionToken}      (method argument)
    - Content-Type: application/json

- Use a DTO for internal deserialization and mapping.

- Convert internal DTO → contract type:
    - com.example.betfair.BetFairIntegrationService.AccountBalance

- IMPORTANT:
    - Do NOT modify the contract interface.
    - Do NOT add any new classes or types inside the interface file.
    - Only create or modify DTO classes under package: com.betfair.integration.dto

- The service implementation MUST:
    - Log outbound requests and responses at DEBUG level (mask or avoid logging sensitive values like passwords or raw tokens).
    - Throw BetfairApiException on any API failure (HTTP errors, JSON-RPC errors, or unexpected response shapes).

----------------------------------------------------------------------

### 2. Add or update DTOs

- Add `AccountBalanceDto` under `com.betfair.integration.dto`  
  if not already present, or update it if needed.

- DTO fields must match the JSON-RPC result fields returned by Betfair getAccountFunds:
    - availableToBetBalance
    - exposure
    - retainedCommission
    - exposureLimit

- Requirements for DTOs:
    - Java 11 compatible (no `record` keyword).
    - Use Lombok (`@Data`) or explicit getters/setters.
    - DTOs are INTERNAL ONLY and must NOT appear in any controller method signatures or other public APIs.

----------------------------------------------------------------------

### 3. Update BetfairController

- Add a new endpoint:

    GET /api/betfair/balance

- It must:
    - Read the session token from the header: X-Session-Token
    - Call service.getBalance(sessionToken)
    - Return the contract type AccountBalance (from the interface), NOT any DTO type.

----------------------------------------------------------------------

### 4. Update Integration Test (BetFairIntegrationServiceIT)

- Extend the existing integration test class to:

    - Verify that login works.
    - Call getBalance(sessionToken) using the token from login.
    - Assert that a non-null AccountBalance is returned (and optionally that some fields are not null).

- The test MUST call the **real Betfair API**, as long as:
    - betfair.app-key
    - betfair.username
    - betfair.password
  are configured with non-placeholder values.

- If any of those are missing or use placeholder values (e.g. CHANGE_ME_*), the test should fail fast with a clear message instead of attempting real API calls.

- Do NOT call placeBet in any integration test.

----------------------------------------------------------------------

### 5. Apply all existing project rules

- Strict separation between DTOs and contract types:
    - Contract types live in com.example.betfair.BetFairIntegrationService.
    - DTOs live in com.betfair.integration.dto.
- Controllers **only** return the contract types (never DTOs).
- Service implementation uses DTOs internally and maps DTO → contract types when returning.
- The BetFairIntegrationService interface file must NOT be modified.
- RestTemplate bean from Step 1 must be used for the HTTP calls.
- Any upstream failure must result in a BetfairApiException being thrown.

----------------------------------------------------------------------

### 6. Output format

Return the **updated full content** of ALL modified files.

Do NOT provide diffs — provide the entire file contents for:

- BetFairIntegrationServiceImpl.java
- BetFairIntegrationServiceIT.java
- BetfairController.java
- Any new or updated DTO class files
- Any required pom.xml or config updates (if changes are needed)

Do not re-return files that were not modified.

----------------------------------------------------------------------
END OF INSTRUCTIONS FOR STEP 2
----------------------------------------------------------------------
