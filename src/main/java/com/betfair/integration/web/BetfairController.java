package com.betfair.integration.web;

import com.betfair.integration.BetfairProperties;
import com.betfair.integration.service.BetFairIntegrationService;
import com.betfair.integration.service.BetFairIntegrationService.AccountBalance;
import com.betfair.integration.service.BetFairIntegrationService.AvailableBet;
import com.betfair.integration.service.BetFairIntegrationService.BetfairApiException;
import com.betfair.integration.service.BetFairIntegrationService.CompetitionSummary;
import com.betfair.integration.service.BetFairIntegrationService.CountryMarket;
import com.betfair.integration.service.BetFairIntegrationService.GetCountriesResponse;
import com.betfair.integration.service.BetFairIntegrationService.PlaceBetRequest;
import com.betfair.integration.service.BetFairIntegrationService.PlaceBetResult;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * REST controller for exposing Betfair integration endpoints to the application.
 *
 * Base URL: /api/betfair
 */
@RestController
@RequestMapping("/api/betfair")
public class BetfairController {

    private final BetFairIntegrationService integrationService;
    private final BetfairProperties betfairProperties;

    public BetfairController(BetFairIntegrationService integrationService,
                             BetfairProperties betfairProperties) {
        this.integrationService = integrationService;
        this.betfairProperties = betfairProperties;
    }

    /**
     * Convenience method: logs in to Betfair and returns a fresh session token.
     * In a real app you'd probably cache this, but this keeps things simple and
     * matches the pattern used in your integration tests.
     */
    private String obtainSessionToken() throws BetfairApiException {
        String username = betfairProperties.getUsername();
        String password = betfairProperties.getPassword();
        if (username == null || username.isEmpty()) {
            throw new BetfairApiException("betfair.username is not configured");
        }
        if (password == null || password.isEmpty()) {
            throw new BetfairApiException("betfair.password is not configured");
        }
        String token = integrationService.login(username, password);
        //String token = "GElL5Jftn0yuNC9a+J/MkvHBgRYRJDeTEBLEjOArsXk=";
        System.out.println(token);
        return token;
    }

    
    // ------------------------------------------------------------------------------------
    // 3) Account balance endpoint
    // ------------------------------------------------------------------------------------

    /**
     * Get account balance and exposure information for the current Betfair account.
     *
     * This wraps BetFairIntegrationService.getBalance(), which in turn calls Betfair's
     * getAccountFunds operation. It returns availableToBetBalance, exposure,
     * retainedCommission and exposureLimit.
     *
     * Example:
     *   GET /api/betfair/account/balance
     */
    @GetMapping("/account/balance")
    public ResponseEntity<AccountBalance> getAccountBalance() {
        System.out.println("Inside account balance)");
        try {
            String sessionToken = obtainSessionToken();
            AccountBalance balance = integrationService.getBalance(sessionToken);
            return ResponseEntity.ok(balance);
        } catch (BetfairApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }
    
    /**
     * Exposes BetFairIntegrationService.getCountries.
     *
     * Returns the list of distinct country codes for which there are
     * competitions for a given event type.
     *
     * Example:
     *   GET /betfair/countries?eventTypeId=1
     */
    @GetMapping("/countries")
    public ResponseEntity<GetCountriesResponse> getCountries(
            @RequestParam("eventTypeId") String eventTypeId) {

        try {
            // 🔹 Get a fresh session token internally
            String sessionToken = obtainSessionToken();

            java.util.List<String> countries =
                    integrationService.getCountries(sessionToken, eventTypeId);

            GetCountriesResponse response = new GetCountriesResponse();
            response.setEventTypeId(eventTypeId);
            response.setCountries(countries);

            return ResponseEntity.ok(response);

        } catch (BetfairApiException e) {
            return ResponseEntity
                    .status(HttpStatus.BAD_GATEWAY)
                    .body(GetCountriesResponse.error("Failed to fetch countries: " + e.getMessage()));
        }
    }
    
    
    
    // ------------------------------------------------------------------------------------
    // 1) Existing-style endpoints (example): competitions by country
    // ------------------------------------------------------------------------------------

    /**
     * Get competitions for a given eventType and country.
     *
     * Example:
     *   GET /api/betfair/competitions?eventTypeId=1&countryCode=GB
     */
    @GetMapping("/competitions")
    public ResponseEntity<List<CompetitionSummary>> getCompetitionsByCountry(
            @RequestParam("eventTypeId") String eventTypeId,
            @RequestParam("countryCode") String countryCode) {

        try {
            String sessionToken = obtainSessionToken();
            List<CompetitionSummary> competitions =
                    integrationService.getCompetitionsByCountry(sessionToken, eventTypeId, countryCode);
            return ResponseEntity.ok(competitions);
        } catch (BetfairApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }

    // ------------------------------------------------------------------------------------
    // 2) NEW: expose getMarketsByCompetition
    // ------------------------------------------------------------------------------------

    /**
     * Get markets for a given competition and event type.
     *
     * This uses the integration method getMarketsByCompetition, which internally
     * calls Betfair's listMarketCatalogue filtered by competitionIds.
     *
     * Example:
     *   GET /api/betfair/markets?eventTypeId=1&competitionId=12345
     */
    @GetMapping("/markets")
    public ResponseEntity<List<CountryMarket>> getMarketsByCompetition(
            @RequestParam("eventTypeId") String eventTypeId,
            @RequestParam("competitionId") String competitionId) {

        try {
            String sessionToken = obtainSessionToken();
            List<CountryMarket> markets =
                    integrationService.getMarketsByCompetition(sessionToken, eventTypeId, competitionId);
            return ResponseEntity.ok(markets);
        } catch (BetfairApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        }
    }

    // ------------------------------------------------------------------------------------
    // 3) Expose getAvailableBets CORRECTLY (by marketId, not competitionId)
    // ------------------------------------------------------------------------------------

    /**
     * Get available exchange prices (back and lay) for a given market, optionally filtered
     * by a start/end date window on the market's start time.
     *
     * Dates are expected as yyyy-MM-dd. The controller will convert them to Instants:
     *   startDate -> startDate at 00:00:00 UTC (inclusive)
     *   endDate   -> next day at 00:00:00 UTC (exclusive upper bound)
     *
     * Example:
     *   GET /api/betfair/prices/available?marketId=1.23456789&startDate=2025-12-07&endDate=2025-12-08
     */
    @GetMapping("/prices/available")
    public ResponseEntity<List<AvailableBet>> getAvailableBets(
            @RequestParam("marketId") String marketId,
            @RequestParam(value = "startDate", required = false) String startDateStr,
            @RequestParam(value = "endDate", required = false) String endDateStr) {

        try {
            String sessionToken = obtainSessionToken();

            Instant startInstant = null;
            Instant endInstant = null;

            // If dates are provided, parse as yyyy-MM-dd and convert to Instants
            if (startDateStr != null && !startDateStr.trim().isEmpty()
                    && endDateStr != null && !endDateStr.trim().isEmpty()) {

                LocalDate startDate = parseToLocalDate(startDateStr);
                LocalDate endDate = parseToLocalDate(endDateStr);

                startInstant = startDate.atStartOfDay().toInstant(ZoneOffset.UTC);
                // endInstant is exclusive upper bound: start of the day AFTER endDate
                endInstant = endDate.plusDays(1).atStartOfDay().toInstant(ZoneOffset.UTC);
            }

            List<AvailableBet> bets =
                    integrationService.getAvailableBets(sessionToken, marketId, startInstant, endInstant);

            return ResponseEntity.ok(bets);

        } catch (BetfairApiException e) {
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        } catch (Exception e) {
            // Parsing or unexpected errors
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
    
    // ------------------------------------------------------------------------------------
    // 4) Expose placeBet (single LIMIT order)
    // ------------------------------------------------------------------------------------

    /**
     * Place a single LIMIT bet on the exchange.
     *
     * This wraps BetFairIntegrationService.placeBet(), which ultimately calls Betfair's
     * placeOrders operation with a single order for the given market, selection, side,
     * price, size and persistence type.
     *
     * Example:
     *   POST /api/betfair/bets
     *   {
     *     "marketId": "1.23456789",
     *     "selectionId": 123456,
     *     "side": "BACK",
     *     "price": 2.5,
     *     "size": 10.0,
     *     "persistenceType": "PERSIST"
     *   }
     */
    @PostMapping("/bets")
    public ResponseEntity<PlaceBetResult> placeBet(@RequestBody PlaceBetRequest request) {
        try {
            // Reuse the same login flow as the other endpoints
            String sessionToken = obtainSessionToken();

            PlaceBetResult result = integrationService.placeBet(sessionToken, request);
            return ResponseEntity.ok(result);

        } catch (BetfairApiException e) {
            // If you have a centralised error mapping, you can delegate to it here
            return ResponseEntity.status(HttpStatus.BAD_GATEWAY).build();
        } catch (Exception e) {
            // Any unexpected error, e.g. JSON mapping or validation issues
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }


    // ------------------------------------------------------------------------------------
    // Helper: robust LocalDate parsing for yyyy-MM-dd or full ISO strings
    // ------------------------------------------------------------------------------------

    private LocalDate parseToLocalDate(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }

        // If it already looks like yyyy-MM-dd, parse directly
        if (value.length() == 10 && value.charAt(4) == '-' && value.charAt(7) == '-') {
            return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
        }

        // If it contains 'T', treat everything before 'T' as date
        int tIndex = value.indexOf('T');
        if (tIndex > 0) {
            String datePart = value.substring(0, tIndex);
            return LocalDate.parse(datePart, DateTimeFormatter.ISO_LOCAL_DATE);
        }

        // Fallback
        return LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE);
    }
}
