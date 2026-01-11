package com.betfair.integration;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.betfair.integration.service.BetFairIntegrationService;
import com.betfair.integration.service.BetFairIntegrationService.AccountBalance;
import com.betfair.integration.service.BetFairIntegrationService.AccountCountry;
import com.betfair.integration.service.BetFairIntegrationService.AvailableBet;
import com.betfair.integration.service.BetFairIntegrationService.CompetitionSummary;
import com.betfair.integration.service.BetFairIntegrationService.CountryMarket;
import com.betfair.integration.service.BetFairIntegrationService.MarketCountrySummary;


@SpringBootTest
public class BetFairIntegrationServiceIT {

	@Autowired
	private BetFairIntegrationService betFairIntegrationService;

	@Autowired
	private BetfairProperties betfairProperties;

	@Test
	void login_shouldReturnSessionToken_whenCredentialsAreConfigured() throws Exception {
		Assertions.assertNotNull(betfairProperties.getAppKey(), "betfair.app-key must be configured");
		Assertions.assertFalse(betfairProperties.getAppKey().isEmpty(), "betfair.app-key must not be empty");

		Assertions.assertNotNull(betfairProperties.getUsername(), "betfair.username must be configured");
		Assertions.assertFalse(betfairProperties.getUsername().isEmpty(), "betfair.username must not be empty");

		Assertions.assertNotNull(betfairProperties.getPassword(), "betfair.password must be configured");
		Assertions.assertFalse(betfairProperties.getPassword().isEmpty(), "betfair.password must not be empty");

		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		Assertions.assertNotNull(token, "Session token must not be null");
		Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");
	}

	@Test
	void getBalance_shouldReturnAccountBalance_whenSessionTokenIsValid() throws Exception {
		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		Assertions.assertNotNull(token);
		Assertions.assertFalse(token.trim().isEmpty());

		AccountBalance balance = betFairIntegrationService.getBalance(token);

		Assertions.assertNotNull(balance, "AccountBalance must not be null");
		Assertions.assertNotNull(balance.getAvailableToBetBalance(), "availableToBetBalance must not be null");
		Assertions.assertNotNull(balance.getExposure(), "exposure must not be null");
		Assertions.assertNotNull(balance.getRetainedCommission(), "retainedCommission must not be null");
		Assertions.assertNotNull(balance.getExposureLimit(), "exposureLimit must not be null");

		// Optional: numeric sanity
		assertNonNegative(balance.getAvailableToBetBalance(), "availableToBetBalance");

		// exposure can be negative on Betfair, so we skip it
	}


	/**
	 * New test for getCountry(sessionToken).
	 *
	 * ⚠ This will call the REAL Betfair Account API (getAccountDetails).
	 */
	@Test
	void getCountry_shouldReturnAccountCountry_whenSessionTokenIsValid() throws Exception {
		// First, obtain a real session token via login()
		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		Assertions.assertNotNull(token, "Session token must not be null");
		Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

		// Then call getCountry() with that token
		AccountCountry country = betFairIntegrationService.getCountry(token);

		// Basic shape checks
		Assertions.assertNotNull(country, "AccountCountry must not be null");
		Assertions.assertNotNull(country.getCurrencyCode(), "currencyCode must not be null");
		Assertions.assertFalse(country.getCurrencyCode().trim().isEmpty(), "currencyCode must not be empty");

		// countryCode / localeCode may be more flexible across accounts,
		// so we just assert non-null; emptiness depends on Betfair config.
		Assertions.assertNotNull(country.getCountryCode(), "countryCode must not be null");
		Assertions.assertNotNull(country.getLocaleCode(), "localeCode must not be null");
	}


	@Test
	@DisplayName("getMarketsByCountry should return markets for a valid country and event type")
	void getMarketsByCountry_shouldReturnMarkets_whenSessionTokenEventTypeAndCountryAreValid() throws Exception {
		// 1. Fail fast if configuration is missing
		org.junit.jupiter.api.Assertions.assertNotNull(
				betfairProperties.getAppKey(), "betfair.app-key must be configured");
		org.junit.jupiter.api.Assertions.assertFalse(
				betfairProperties.getAppKey().isEmpty(), "betfair.app-key must not be empty");

		org.junit.jupiter.api.Assertions.assertNotNull(
				betfairProperties.getUsername(), "betfair.username must be configured");
		org.junit.jupiter.api.Assertions.assertFalse(
				betfairProperties.getUsername().isEmpty(), "betfair.username must not be empty");

		org.junit.jupiter.api.Assertions.assertNotNull(
				betfairProperties.getPassword(), "betfair.password must be configured");
		org.junit.jupiter.api.Assertions.assertFalse(
				betfairProperties.getPassword().isEmpty(), "betfair.password must not be empty");

		// 2. Get a real session token via login()
		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		org.junit.jupiter.api.Assertions.assertNotNull(token, "Session token must not be null");
		org.junit.jupiter.api.Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

		// 3. Call getMarketsByCountry() for Football (eventTypeId "1") in Great Britain ("GB")
		String eventTypeId = "1";    // Soccer / Football
		String countryCode = "GB";   // Great Britain

		java.util.List<CountryMarket> markets =
				betFairIntegrationService.getMarketsByCountry(token, eventTypeId, countryCode);

		org.junit.jupiter.api.Assertions.assertNotNull(markets, "Market list must not be null");

		// We don't strictly assert non-empty (off-season or no markets is possible),
		// but if there ARE markets, we do some sanity checks.
		if (!markets.isEmpty()) {
			CountryMarket first = markets.get(0);

			org.junit.jupiter.api.Assertions.assertNotNull(
					first.getMarketId(), "marketId must not be null");
			org.junit.jupiter.api.Assertions.assertFalse(
					first.getMarketId().trim().isEmpty(), "marketId must not be empty");

			org.junit.jupiter.api.Assertions.assertNotNull(
					first.getMarketName(), "marketName must not be null");
			org.junit.jupiter.api.Assertions.assertFalse(
					first.getMarketName().trim().isEmpty(), "marketName must not be empty");

			org.junit.jupiter.api.Assertions.assertNotNull(
					first.getCountryCode(), "countryCode must not be null");
			org.junit.jupiter.api.Assertions.assertFalse(
					first.getCountryCode().trim().isEmpty(), "countryCode must not be empty");

			// Competition name might occasionally be missing for edge cases,
			// but in normal football markets it's usually populated.
			// So we just assert non-null, not non-empty.
			org.junit.jupiter.api.Assertions.assertNotNull(
					first.getCompetitionName(), "competitionName must not be null");

			org.junit.jupiter.api.Assertions.assertNotNull(
					first.getRunners(), "runners list must not be null");
			if (!first.getRunners().isEmpty()) {
				CountryMarket.Runner runner = first.getRunners().get(0);
				org.junit.jupiter.api.Assertions.assertTrue(
						runner.getSelectionId() != 0L, "selectionId should be non-zero for a runner");
				org.junit.jupiter.api.Assertions.assertNotNull(
						runner.getRunnerName(), "runnerName must not be null");
				org.junit.jupiter.api.Assertions.assertFalse(
						runner.getRunnerName().trim().isEmpty(), "runnerName must not be empty");
			}
		}
	}
	@Test
	@DisplayName("getCountries should return distinct country codes that have markets/competitions for a valid event type")
	void getCountries_shouldReturnCountries_whenSessionTokenAndEventTypeAreValid() throws Exception {
	    // Arrange: obtain a real session token via login()
	    String token = betFairIntegrationService.login(
	            betfairProperties.getUsername(),
	            betfairProperties.getPassword()
	    );

	    Assertions.assertNotNull(token, "Session token must not be null");
	    Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

	    // Use a well-known event type id, e.g. Soccer = "1"
	    String eventTypeId = "1";

	    // Act
	    java.util.List<String> countries =
	            betFairIntegrationService.getCountries(token, eventTypeId);

	    // Assert
	    Assertions.assertNotNull(countries, "Result list must not be null");

	    if (!countries.isEmpty()) {
	        // Non-empty elements
	        for (String code : countries) {
	            Assertions.assertNotNull(code, "Country code must not be null");
	            Assertions.assertFalse(code.trim().isEmpty(), "Country code must not be empty");
	        }

	        // Ensure list contains distinct elements only
	        java.util.Set<String> unique = new java.util.LinkedHashSet<>(countries);
	        Assertions.assertEquals(
	                unique.size(),
	                countries.size(),
	                "Country list should not contain duplicate country codes"
	        );
	    }
	}


	
	@Test
	@DisplayName("getAllMarketCountries should return countries with market counts for a valid event type")
	void getAllMarketCountries_shouldReturnCountries_whenSessionTokenIsValid() throws Exception {
		// Arrange: obtain a real session token via login()
		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		Assertions.assertNotNull(token, "Session token must not be null");
		Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

		// Use a well-known event type id, e.g. Soccer = "1"
		String eventTypeId = "1";

		// Act
		java.util.List<MarketCountrySummary> countries =
				betFairIntegrationService.getAllMarketCountries(token, eventTypeId);

		// Assert
		Assertions.assertNotNull(countries, "Result list must not be null");

		if (!countries.isEmpty()) {
			MarketCountrySummary first = countries.get(0);
			Assertions.assertNotNull(first.getCountryCode(), "countryCode must not be null");
			Assertions.assertFalse(first.getCountryCode().trim().isEmpty(), "countryCode must not be empty");
			Assertions.assertTrue(first.getMarketCount() >= 0, "marketCount must be >= 0");
		}
	}

	@Test
	@DisplayName("getAvailableBets should return available prices with runner names, event name and optional handicap when a real market exists")
	void getAvailableBets_shouldReturnAvailablePrices_whenMarketExists() throws Exception {
	    // 1. Basic config sanity checks
	    Assertions.assertNotNull(
	            betfairProperties.getAppKey(), "betfair.app-key must be configured");
	    Assertions.assertFalse(
	            betfairProperties.getAppKey().isEmpty(), "betfair.app-key must not be empty");

	    Assertions.assertNotNull(
	            betfairProperties.getUsername(), "betfair.username must be configured");
	    Assertions.assertFalse(
	            betfairProperties.getUsername().isEmpty(), "betfair.username must not be empty");

	    Assertions.assertNotNull(
	            betfairProperties.getPassword(), "betfair.password must be configured");
	    Assertions.assertFalse(
	            betfairProperties.getPassword().isEmpty(), "betfair.password must not be empty");

	    // 2. Log in to Betfair
	    String token = betFairIntegrationService.login(
	            betfairProperties.getUsername(),
	            betfairProperties.getPassword()
	    );

	    Assertions.assertNotNull(token, "Session token must not be null");
	    Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

	    // 3. Pick an event type + country
	    String eventTypeId = "1";   // Soccer / Football
	    String countryCode = "GB";  // Great Britain

	    // 4. Get competitions in that country
	    List<BetFairIntegrationService.CompetitionSummary> competitions =
	            betFairIntegrationService.getCompetitionsByCountry(token, eventTypeId, countryCode);

	    Assertions.assertNotNull(competitions, "Competitions list must not be null");
	    Assertions.assertFalse(competitions.isEmpty(),
	            "There should be at least one competition in GB for eventTypeId=1 to test available bets");

	    BetFairIntegrationService.CompetitionSummary firstCompetition = competitions.get(0);
	    String competitionId = firstCompetition.getId();

	    Assertions.assertNotNull(competitionId, "competition id must not be null");
	    Assertions.assertFalse(competitionId.trim().isEmpty(), "competition id must not be empty");

	    // 5. Get markets for that competition (this is how we obtain a REAL marketId)
	    List<BetFairIntegrationService.CountryMarket> markets =
	            betFairIntegrationService.getMarketsByCompetition(token, eventTypeId, competitionId);

	    Assertions.assertNotNull(markets, "Markets list must not be null");
	    Assertions.assertFalse(markets.isEmpty(),
	            "There should be at least one market for the chosen competition to test available bets");

	    BetFairIntegrationService.CountryMarket firstMarket = markets.get(0);
	    String marketId = firstMarket.getMarketId();

	    Assertions.assertNotNull(marketId, "marketId must not be null");
	    Assertions.assertFalse(marketId.trim().isEmpty(), "marketId must not be empty");

	    // 6. Choose a date range around 'now'
	    Instant startDate = Instant.now().minus(7, ChronoUnit.DAYS);
	    Instant endDate = Instant.now().plus(7, ChronoUnit.DAYS);

	    // 7. Call getAvailableBets with a REAL marketId
	    List<AvailableBet> availableBets =
	            betFairIntegrationService.getAvailableBets(token, marketId, startDate, endDate);

	    Assertions.assertNotNull(availableBets, "availableBets must not be null");

	    // It’s possible there are temporarily no prices; don't fail on emptiness.
	    if (!availableBets.isEmpty()) {
	        AvailableBet bet = availableBets.get(0);

	        Assertions.assertNotNull(bet.getMarketId(), "bet.marketId must not be null");
	        Assertions.assertFalse(bet.getMarketId().trim().isEmpty(), "bet.marketId must not be empty");

	        // eventName should be the full fixture, e.g. "Burnley v Chelsea"
	        Assertions.assertNotNull(bet.getEventName(), "eventName must not be null");
	        Assertions.assertFalse(bet.getEventName().trim().isEmpty(), "eventName must not be empty");

	        Assertions.assertTrue(bet.getSelectionId() > 0, "selectionId should be > 0");

	        // runnerName should be populated from listMarketCatalogue
	        Assertions.assertNotNull(bet.getRunnerName(), "runnerName must not be null");
	        Assertions.assertFalse(bet.getRunnerName().trim().isEmpty(), "runnerName must not be empty");

	        // NEW: handicap is optional (non-handicap markets will legitimately be null),
	        // but if present it must be a real number.
	        Double handicap = bet.getHandicap();
	        if (handicap != null) {
	            Assertions.assertFalse(Double.isNaN(handicap), "handicap must be a real number when present");
	        }

	        // Optional: sanity checks on price ladders
	        if (!bet.getAvailableToBack().isEmpty()) {
	            Assertions.assertTrue(
	                    bet.getAvailableToBack().get(0).getPrice() >= 0.0,
	                    "First back price should be >= 0.0"
	            );
	        }
	        if (!bet.getAvailableToLay().isEmpty()) {
	            Assertions.assertTrue(
	                    bet.getAvailableToLay().get(0).getPrice() >= 0.0,
	                    "First lay price should be >= 0.0"
	            );
	        }
	    }
	}


	@Test
	@DisplayName("getCompetitionsByCountry should return competitions for a valid country and event type")
	void getCompetitionsByCountry_shouldReturnCompetitions_whenSessionTokenIsValid() throws Exception {
		// Arrange: obtain a real session token via login()
		String token = betFairIntegrationService.login(
				betfairProperties.getUsername(),
				betfairProperties.getPassword()
				);

		Assertions.assertNotNull(token, "Session token must not be null");
		Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

		String eventTypeId = "1";  // Soccer
		String countryCode = "GB"; // Great Britain

		// Act
		java.util.List<CompetitionSummary> competitions =
				betFairIntegrationService.getCompetitionsByCountry(token, eventTypeId, countryCode);

		// Assert
		Assertions.assertNotNull(competitions, "Result list must not be null");
		Assertions.assertFalse(competitions.isEmpty(), "There should be at least one competition in GB for eventTypeId=1");

		CompetitionSummary first = competitions.get(0);
		Assertions.assertNotNull(first.getId(), "competition id must not be null");
		Assertions.assertFalse(first.getId().trim().isEmpty(), "competition id must not be empty");

		Assertions.assertNotNull(first.getName(), "competition name must not be null");
		Assertions.assertFalse(first.getName().trim().isEmpty(), "competition name must not be empty");

		// marketCount should be >= 0 (0 is technically possible but unlikely here)
		Assertions.assertTrue(first.getMarketCount() >= 0, "marketCount should not be negative");
	}

    @Test
    @DisplayName("getMarketsByCompetition should return markets for a valid competition and event type")
    void getMarketsByCompetition_shouldReturnMarkets_whenSessionTokenCompetitionAndEventTypeAreValid() throws Exception {
        // 1. Fail fast if configuration is missing
        org.junit.jupiter.api.Assertions.assertNotNull(
                betfairProperties.getAppKey(), "betfair.app-key must be configured");
        org.junit.jupiter.api.Assertions.assertFalse(
                betfairProperties.getAppKey().isEmpty(), "betfair.app-key must not be empty");

        org.junit.jupiter.api.Assertions.assertNotNull(
                betfairProperties.getUsername(), "betfair.username must be configured");
        org.junit.jupiter.api.Assertions.assertFalse(
                betfairProperties.getUsername().isEmpty(), "betfair.username must not be empty");

        org.junit.jupiter.api.Assertions.assertNotNull(
                betfairProperties.getPassword(), "betfair.password must be configured");
        org.junit.jupiter.api.Assertions.assertFalse(
                betfairProperties.getPassword().isEmpty(), "betfair.password must not be empty");

        // 2. Get a real session token via login()
        String token = betFairIntegrationService.login(
                betfairProperties.getUsername(),
                betfairProperties.getPassword()
        );

        org.junit.jupiter.api.Assertions.assertNotNull(token, "Session token must not be null");
        org.junit.jupiter.api.Assertions.assertFalse(token.trim().isEmpty(), "Session token must not be empty");

        // 3. First get competitions for an event type and country
        String eventTypeId = "1";   // Soccer / Football
        String countryCode = "GB";  // Great Britain

        java.util.List<CompetitionSummary> competitions =
                betFairIntegrationService.getCompetitionsByCountry(token, eventTypeId, countryCode);

        org.junit.jupiter.api.Assertions.assertNotNull(competitions, "Competitions list must not be null");
        org.junit.jupiter.api.Assertions.assertFalse(competitions.isEmpty(),
                "There should be at least one competition in GB for eventTypeId=1 to test markets by competition");

        CompetitionSummary firstCompetition = competitions.get(0);
        String competitionId = firstCompetition.getId();

        org.junit.jupiter.api.Assertions.assertNotNull(competitionId, "competition id must not be null");
        org.junit.jupiter.api.Assertions.assertFalse(competitionId.trim().isEmpty(), "competition id must not be empty");

        // 4. Call getMarketsByCompetition for that competition
        java.util.List<CountryMarket> markets =
                betFairIntegrationService.getMarketsByCompetition(token, eventTypeId, competitionId);

        org.junit.jupiter.api.Assertions.assertNotNull(markets, "Market list must not be null");

        // We don't strictly assert non-empty because it's possible there are temporarily no markets,
        // but if there ARE markets, we sanity-check the first one.
        if (!markets.isEmpty()) {
            CountryMarket first = markets.get(0);

            org.junit.jupiter.api.Assertions.assertNotNull(
                    first.getMarketId(), "marketId must not be null");
            org.junit.jupiter.api.Assertions.assertFalse(
                    first.getMarketId().trim().isEmpty(), "marketId must not be empty");

            org.junit.jupiter.api.Assertions.assertNotNull(
                    first.getMarketName(), "marketName must not be null");
            org.junit.jupiter.api.Assertions.assertFalse(
                    first.getMarketName().trim().isEmpty(), "marketName must not be empty");

            // competitionName and countryCode are more flexible across accounts,
            // so we just assert non-null.
            org.junit.jupiter.api.Assertions.assertNotNull(
                    first.getCompetitionName(), "competitionName must not be null");

            org.junit.jupiter.api.Assertions.assertNotNull(
                    first.getCountryCode(), "countryCode must not be null");

            // If runners are present, do a basic sanity check
            if (!first.getRunners().isEmpty()) {
                CountryMarket.Runner r = first.getRunners().get(0);
                org.junit.jupiter.api.Assertions.assertTrue(
                        r.getSelectionId() > 0, "selectionId must be > 0 when present");
                org.junit.jupiter.api.Assertions.assertNotNull(
                        r.getRunnerName(), "runnerName must not be null when present");
            }
        }
    }

	
	// --------------------------------------------------------------
	// Helper method — MUST be inside the same class
	// --------------------------------------------------------------
	private void assertNonNegative(BigDecimal value, String fieldName) {
		if (value == null) return;
		Assertions.assertTrue(
				value.compareTo(BigDecimal.ZERO) >= 0,
				fieldName + " must not be negative"
				);
	}
}
