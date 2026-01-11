package com.betfair.integration.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;


import com.fasterxml.jackson.annotation.JsonCreator;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Atomic integration layer for Betfair Exchange API.
 *
 * Assumes:
 *  - Session token obtained via login()
 *  - App Key configured elsewhere
 */
public interface BetFairIntegrationService {

    // ---------------------------------------------------------------------
    // AUTH / ACCOUNT
    // ---------------------------------------------------------------------

    String login(String username, String password) throws BetfairApiException;

    AccountBalance getBalance(String sessionToken) throws BetfairApiException;

    AccountCountry getCountry(String sessionToken) throws BetfairApiException;

    List<String> getCountries(String sessionToken, String eventTypeId) throws BetfairApiException;

    // ---------------------------------------------------------------------
    // COMPETITIONS & MARKETS
    // ---------------------------------------------------------------------

    List<CompetitionSummary> getCompetitionsByCountry(String sessionToken,
                                                      String eventTypeId,
                                                      String countryCode)
            throws BetfairApiException;

    List<MarketCountrySummary> getAllMarketCountries(String sessionToken,
                                                     String eventTypeId)
            throws BetfairApiException;

    List<CountryMarket> getMarketsByCountry(String sessionToken,
                                            String eventTypeId,
                                            String countryCode)
            throws BetfairApiException;

    List<CountryMarket> getMarketsByCompetition(String sessionToken,
                                                String eventTypeId,
                                                String competitionId)
            throws BetfairApiException;

    // ---------------------------------------------------------------------
    // PRICES (EX_BEST_OFFERS)
    // ---------------------------------------------------------------------

    /**
     * Gets runner-level prices for a market, including:
     *  - back/lay ladders
     *  - runnerName (via catalogue lookup)
     *  - eventName
     *  - handicap (NEW)
     */
    List<AvailableBet> getAvailableBets(String sessionToken,
                                        String marketId,
                                        Instant startDate,
                                        Instant endDate)
            throws BetfairApiException;

    // ---------------------------------------------------------------------
    // PLACE BET
    // ---------------------------------------------------------------------

    PlaceBetResult placeBet(String sessionToken, PlaceBetRequest request)
            throws BetfairApiException;

    // =====================================================================
    // ======================   DTO DEFINITIONS   ===========================
    // =====================================================================

    // ---------------------------------------------------------------------
    // Account
    // ---------------------------------------------------------------------

    final class AccountBalance {
        private final BigDecimal availableToBetBalance;
        private final BigDecimal exposure;
        private final BigDecimal retainedCommission;
        private final BigDecimal exposureLimit;

        public AccountBalance(BigDecimal availableToBetBalance,
                              BigDecimal exposure,
                              BigDecimal retainedCommission,
                              BigDecimal exposureLimit) {
            this.availableToBetBalance = availableToBetBalance;
            this.exposure = exposure;
            this.retainedCommission = retainedCommission;
            this.exposureLimit = exposureLimit;
        }

        public BigDecimal getAvailableToBetBalance() { return availableToBetBalance; }
        public BigDecimal getExposure() { return exposure; }
        public BigDecimal getRetainedCommission() { return retainedCommission; }
        public BigDecimal getExposureLimit() { return exposureLimit; }
    }

    final class AccountCountry {
        private final String currencyCode;
        private final String countryCode;
        private final String localeCode;

        public AccountCountry(String currencyCode,
                              String countryCode,
                              String localeCode) {
            this.currencyCode = currencyCode;
            this.countryCode = countryCode;
            this.localeCode = localeCode;
        }

        public String getCurrencyCode() { return currencyCode; }
        public String getCountryCode() { return countryCode; }
        public String getLocaleCode() { return localeCode; }
    }

    // ---------------------------------------------------------------------
    // Countries response wrapper
    // ---------------------------------------------------------------------

    final class GetCountriesResponse {
        private String eventTypeId;
        private List<String> countries;
        private String error;

        public String getEventTypeId() { return eventTypeId; }
        public void setEventTypeId(String eventTypeId) { this.eventTypeId = eventTypeId; }

        public List<String> getCountries() { return countries; }
        public void setCountries(List<String> countries) { this.countries = countries; }

        public String getError() { return error; }
        public void setError(String error) { this.error = error; }

        public static GetCountriesResponse error(String message) {
            GetCountriesResponse r = new GetCountriesResponse();
            r.setError(message);
            return r;
        }
    }

    // ---------------------------------------------------------------------
    // CompetitionSummary
    // ---------------------------------------------------------------------

    final class CompetitionSummary {
        private final String id;
        private final String name;
        private final int marketCount;

        public CompetitionSummary(String id, String name, int marketCount) {
            this.id = id;
            this.name = name;
            this.marketCount = marketCount;
        }

        public String getId() { return id; }
        public String getName() { return name; }
        public int getMarketCount() { return marketCount; }
    }

    // ---------------------------------------------------------------------
    // MarketCountrySummary
    // ---------------------------------------------------------------------

    final class MarketCountrySummary {
        private final String countryCode;
        private final int marketCount;

        public MarketCountrySummary(String countryCode, int marketCount) {
            this.countryCode = countryCode;
            this.marketCount = marketCount;
        }

        public String getCountryCode() { return countryCode; }
        public int getMarketCount() { return marketCount; }
    }

    // ---------------------------------------------------------------------
    // CountryMarket (single market summary)
    // ---------------------------------------------------------------------

    final class CountryMarket {
        private final String marketId;
        private final String marketName;
        private final String competitionName;
        private final String countryCode;
        private final List<Runner> runners;

        public CountryMarket(String marketId,
                             String marketName,
                             String competitionName,
                             String countryCode,
                             List<Runner> runners) {
            this.marketId = marketId;
            this.marketName = marketName;
            this.competitionName = competitionName;
            this.countryCode = countryCode;
            this.runners = runners;
        }

        public String getMarketId() { return marketId; }
        public String getMarketName() { return marketName; }
        public String getCompetitionName() { return competitionName; }
        public String getCountryCode() { return countryCode; }
        public List<Runner> getRunners() { return runners; }

        public static final class Runner {
            private final long selectionId;
            private final String runnerName;

            public Runner(long selectionId,
                          String runnerName) {
                this.selectionId = selectionId;
                this.runnerName = runnerName;
            }

            public long getSelectionId() { return selectionId; }
            public String getRunnerName() { return runnerName; }
        }
    }

    // ---------------------------------------------------------------------
    // AVAILABLE BET DTO (INCLUDES HANDICAP)
    // ---------------------------------------------------------------------

    final class AvailableBet {

        private String marketId;
        private String eventName;
        private long selectionId;
        private String runnerName;

        // NEW — handicap from Betfair marketBook runner entry
        private Double handicap;

        private List<PriceSize> availableToBack = new ArrayList<>();
        private List<PriceSize> availableToLay  = new ArrayList<>();

        public AvailableBet() {}

        public String getMarketId() { return marketId; }
        public void setMarketId(String marketId) { this.marketId = marketId; }

        public String getEventName() { return eventName; }
        public void setEventName(String eventName) { this.eventName = eventName; }

        public long getSelectionId() { return selectionId; }
        public void setSelectionId(long selectionId) { this.selectionId = selectionId; }

        public String getRunnerName() { return runnerName; }
        public void setRunnerName(String runnerName) { this.runnerName = runnerName; }

        // NEW
        public Double getHandicap() { return handicap; }
        public void setHandicap(Double handicap) { this.handicap = handicap; }

        public List<PriceSize> getAvailableToBack() { return availableToBack; }
        public void setAvailableToBack(List<PriceSize> availableToBack) {
            this.availableToBack = availableToBack != null ? availableToBack : new ArrayList<>();
        }

        public List<PriceSize> getAvailableToLay() { return availableToLay; }
        public void setAvailableToLay(List<PriceSize> availableToLay) {
            this.availableToLay = availableToLay != null ? availableToLay : new ArrayList<>();
        }

        // Nested DTO type
        public static class PriceSize {
            private double price;
            private double size;

            public PriceSize() {}
            public PriceSize(double price, double size) {
                this.price = price;
                this.size = size;
            }

            public double getPrice() { return price; }
            public void setPrice(double price) { this.price = price; }

            public double getSize() { return size; }
            public void setSize(double size) { this.size = size; }

            @Override
            public String toString() {
                return "PriceSize{price=" + price + ", size=" + size + "}";
            }
        }

        @Override
        public String toString() {
            return "AvailableBet{" +
                    "marketId='" + marketId + '\'' +
                    ", eventName='" + eventName + '\'' +
                    ", selectionId=" + selectionId +
                    ", runnerName='" + runnerName + '\'' +
                    ", handicap=" + handicap +
                    ", availableToBack=" + availableToBack +
                    ", availableToLay=" + availableToLay +
                    '}';
        }
    }

    // ---------------------------------------------------------------------
    // Place bet request / response
    // ---------------------------------------------------------------------

    final class PlaceBetRequest {
        private final String marketId;
        private final long selectionId;
        private final Side side;
        private final BigDecimal price;
        private final BigDecimal size;
        private final PersistenceType persistenceType;

        @JsonCreator
        public PlaceBetRequest(
                @JsonProperty("marketId") String marketId,
                @JsonProperty("selectionId") long selectionId,
                @JsonProperty("side") Side side,
                @JsonProperty("price") BigDecimal price,
                @JsonProperty("size") BigDecimal size,
                @JsonProperty("persistenceType") PersistenceType persistenceType) {
            this.marketId = marketId;
            this.selectionId = selectionId;
            this.side = side;
            this.price = price;
            this.size = size;
            this.persistenceType = persistenceType;
        }

        public String getMarketId() { return marketId; }
        public long getSelectionId() { return selectionId; }
        public Side getSide() { return side; }
        public BigDecimal getPrice() { return price; }
        public BigDecimal getSize() { return size; }
        public PersistenceType getPersistenceType() { return persistenceType; }

        public enum Side { BACK, LAY }

        public enum PersistenceType {
            LAPSE, PERSIST, MARKET_ON_CLOSE
        }
    }

    final class PlaceBetResult {
        private final String betId;
        private final BetStatus status;
        private final String errorCode;
        private final BigDecimal sizeMatched;
        private final BigDecimal averagePriceMatched;

        public PlaceBetResult(String betId,
                              BetStatus status,
                              String errorCode,
                              BigDecimal sizeMatched,
                              BigDecimal averagePriceMatched) {
            this.betId = betId;
            this.status = status;
            this.errorCode = errorCode;
            this.sizeMatched = sizeMatched;
            this.averagePriceMatched = averagePriceMatched;
        }

        public String getBetId() { return betId; }
        public BetStatus getStatus() { return status; }
        public String getErrorCode() { return errorCode; }
        public BigDecimal getSizeMatched() { return sizeMatched; }
        public BigDecimal getAveragePriceMatched() { return averagePriceMatched; }

        public enum BetStatus { SUCCESS, FAILURE, TIMEOUT }
    }

    // ---------------------------------------------------------------------
    // Exception wrapper
    // ---------------------------------------------------------------------

    class BetfairApiException extends Exception {
        public BetfairApiException(String message) { super(message); }
        public BetfairApiException(String message, Throwable cause) { super(message, cause); }
        public BetfairApiException(String message, String err, Map<String, Object> raw) {
            super(message + " (Betfair error: " + err + ")");
        }
    }
}
