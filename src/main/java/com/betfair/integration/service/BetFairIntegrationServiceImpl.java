package com.betfair.integration.service;

import com.betfair.integration.BetfairProperties;
import com.betfair.integration.service.BetFairIntegrationService.CountryMarket.Runner;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.beans.factory.annotation.Value;



@Service
public class BetFairIntegrationServiceImpl implements BetFairIntegrationService {

	private static final Logger log = LoggerFactory.getLogger(BetFairIntegrationServiceImpl.class);

	private static final String LOGIN_URL = "https://identitysso.betfair.com/api/login";

	private final RestTemplate restTemplate;
	private final BetfairProperties properties;
	private final ObjectMapper objectMapper;


	public BetFairIntegrationServiceImpl(RestTemplate restTemplate,
			BetfairProperties properties) {
		this.restTemplate = restTemplate;
		this.properties = properties;
		this.objectMapper = new ObjectMapper();
	}

	@Override
	public String login(String username, String password) throws BetfairApiException {
		
		System.out.println("password = " + password);
		
		String effectiveUsername = username != null ? username : properties.getUsername();
		String effectivePassword = password != null ? password : properties.getPassword();

		if (effectiveUsername == null || effectiveUsername.isEmpty()) {
			throw new BetfairApiException("Betfair username is not configured or provided");
		}
		if (effectivePassword == null || effectivePassword.isEmpty()) {
			throw new BetfairApiException("Betfair password is not configured or provided");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}

		
		System.out.println("Calling Betfair login for user '" + effectiveUsername + "'");
		log.info("Calling Betfair login for user '{}'", effectiveUsername);
		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_FORM_URLENCODED);
		headers.setAccept(List.of(MediaType.APPLICATION_JSON, MediaType.TEXT_PLAIN));
		headers.set("X-Application", properties.getAppKey());

		MultiValueMap<String, String> form = new LinkedMultiValueMap<>();
		form.add("username", effectiveUsername);
		form.add("password", effectivePassword);

		HttpEntity<MultiValueMap<String, String>> requestEntity = new HttpEntity<>(form, headers);

		ResponseEntity<String> responseEntity;
		try {
			responseEntity = restTemplate.exchange(
					LOGIN_URL,
					HttpMethod.POST,
					requestEntity,
					String.class
					);
		} catch (RestClientException ex) {
			log.error("Error calling Betfair login API", ex);
			throw new BetfairApiException("Network or client error calling Betfair login", ex);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair login response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair login failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair login returned empty response");
		}

		String trimmed = new String(body.getBytes(StandardCharsets.UTF_8), StandardCharsets.UTF_8).trim();

		// Support both JSON and legacy key/value response formats.
		String sessionToken = null;
		String loginStatus = null;
		String error = null;

		if (trimmed.startsWith("{")) {
			// JSON: {"token":"...","status":"SUCCESS","error":""}
			try {
				JsonNode root = objectMapper.readTree(trimmed);
				if (root.hasNonNull("token")) {
					sessionToken = root.get("token").asText();
				}
				if (root.hasNonNull("status")) {
					loginStatus = root.get("status").asText();
				}
				if (root.hasNonNull("error")) {
					error = root.get("error").asText();
				}
			} catch (IOException e) {
				log.error("Failed to parse Betfair login JSON response", e);
				throw new BetfairApiException("Failed to parse Betfair login JSON response", e);
			}
		} else {
			// Legacy format: sessionToken=...&loginStatus=SUCCESS&error=...
			String[] parts = trimmed.split("&");
			for (String part : parts) {
				String[] kv = part.split("=", 2);
				if (kv.length == 2) {
					String key = kv[0];
					String value = kv[1];
					if ("sessionToken".equalsIgnoreCase(key) || "token".equalsIgnoreCase(key)) {
						sessionToken = value;
					} else if ("loginStatus".equalsIgnoreCase(key) || "status".equalsIgnoreCase(key)) {
						loginStatus = value;
					} else if ("error".equalsIgnoreCase(key)) {
						error = value;
					}
				}
			}
		}

		if (loginStatus != null && !"SUCCESS".equalsIgnoreCase(loginStatus)) {
			String message = "Betfair login failed, status=" + loginStatus;
			if (error != null && !error.isEmpty()) {
				message += ", error=" + error;
			}
			throw new BetfairApiException(message);
		}
		if (sessionToken == null || sessionToken.isEmpty()) {
			throw new BetfairApiException("Betfair login did not return a sessionToken/token");
		}

		return sessionToken;
	}

	@Override
	public java.util.List<String> getCountries(String sessionToken,
	                                           String eventTypeId) throws BetfairApiException {

	    if (sessionToken == null || sessionToken.trim().isEmpty()) {
	        throw new BetfairApiException("Session token must be provided for getCountries");
	    }
	    if (eventTypeId == null || eventTypeId.trim().isEmpty()) {
	        throw new BetfairApiException("eventTypeId must not be empty");
	    }
	    if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
	        throw new BetfairApiException("Betfair app key is not configured");
	    }

	    final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

	    /*
	      New implementation: derive the country list from Betfair's listCountries
	      instead of listCompetitions.

	      JSON-RPC request → listCountries

	      {
	        "jsonrpc": "2.0",
	        "method": "SportsAPING/v1.0/listCountries",
	        "params": {
	          "filter": {
	            "eventTypeIds": ["<eventTypeId>"]
	          }
	        },
	        "id": 1
	      }

	      Response items look like:

	      [
	        {
	          "countryCode": "GB",
	          "marketCount": 123
	        },
	        ...
	      ]

	      We collect distinct non-empty countryCode values into a list.
	     */
	    String jsonRequest =
	            "{"
	                    + "\"jsonrpc\":\"2.0\","
	                    + "\"method\":\"SportsAPING/v1.0/listCountries\","
	                    + "\"params\":{"
	                    + "   \"filter\":{"
	                    + "       \"eventTypeIds\":[\"" + eventTypeId + "\"]"
	                    + "   }"
	                    + "},"
	                    + "\"id\":1"
	                    + "}";

	    HttpHeaders headers = new HttpHeaders();
	    headers.setContentType(MediaType.APPLICATION_JSON);
	    headers.set("X-Application", properties.getAppKey());
	    headers.set("X-Authentication", sessionToken);

	    HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

	    ResponseEntity<String> responseEntity;
	    try {
	        responseEntity = restTemplate.exchange(
	                url,
	                HttpMethod.POST,
	                requestEntity,
	                String.class
	        );
	    } catch (Exception e) {
	        log.error("Error calling Betfair listCountries API for getCountries", e);
	        throw new BetfairApiException("Network or client error calling getCountries", e);
	    }

	    HttpStatusCode status = responseEntity.getStatusCode();
	    String body = responseEntity.getBody();
	    log.debug("Betfair getCountries (listCountries) response status: {}, body: {}", status, body);

	    if (status != HttpStatus.OK) {
	        throw new BetfairApiException("Betfair getCountries failed with HTTP status " + status.value());
	    }
	    if (body == null || body.trim().isEmpty()) {
	        throw new BetfairApiException("Betfair getCountries returned empty response");
	    }

	    try {
	        JsonNode root = objectMapper.readTree(body);

	        // JSON-RPC error handling
	        if (root.has("error") && !root.get("error").isNull()) {
	            JsonNode errorNode = root.get("error");
	            String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
	            String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
	            throw new BetfairApiException(
	                    "Betfair getCountries returned error: " + message + " (code=" + code + ")"
	            );
	        }

	        JsonNode resultNode = root.get("result");
	        if (resultNode == null || !resultNode.isArray()) {
	            throw new BetfairApiException("Betfair getCountries response missing 'result' array");
	        }

	        // Use LinkedHashSet for deterministic order + de-duplication
	        java.util.Set<String> countryCodes = new java.util.LinkedHashSet<>();

	        for (JsonNode item : resultNode) {
	            if (item == null || item.isNull()) {
	                continue;
	            }

	            JsonNode codeNode = item.get("countryCode");
	            if (codeNode == null || codeNode.isNull()) {
	                continue;
	            }

	            String countryCode = codeNode.asText(null);
	            if (countryCode != null) {
	                countryCode = countryCode.trim();
	                if (!countryCode.isEmpty()) {
	                    countryCodes.add(countryCode);
	                }
	            }
	        }

	        return new java.util.ArrayList<>(countryCodes);

	    } catch (BetfairApiException e) {
	        throw e;
	    } catch (Exception e) {
	        log.error("Failed to parse Betfair getCountries JSON response", e);
	        throw new BetfairApiException("Failed to parse Betfair getCountries JSON response", e);
	    }
	}


	
    @Override
    public java.util.List<CompetitionSummary> getCompetitionsByCountry(String sessionToken,
                                                                       String eventTypeId,
                                                                       String countryCode)
            throws BetfairApiException {

        if (sessionToken == null || sessionToken.trim().isEmpty()) {
            throw new BetfairApiException("Session token must be provided for getCompetitionsByCountry");
        }
        if (eventTypeId == null || eventTypeId.trim().isEmpty()) {
            throw new BetfairApiException("eventTypeId must not be empty");
        }
        if (countryCode == null || countryCode.trim().isEmpty()) {
            throw new BetfairApiException("countryCode must not be empty");
        }
        if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
            throw new BetfairApiException("Betfair app key is not configured");
        }

        final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

        /*
          JSON-RPC request → listCompetitions
          Method: SportsAPING/v1.0/listCompetitions

          params:
          {
            "filter": {
              "eventTypeIds": [ "<eventTypeId>" ],
              "marketCountries": [ "<countryCode>" ]
            }
          }
        */
        String jsonRequest =
                "{"
                        + "\"jsonrpc\":\"2.0\","
                        + "\"method\":\"SportsAPING/v1.0/listCompetitions\","
                        + "\"params\":{"
                        + "   \"filter\":{"
                        + "       \"eventTypeIds\":[\"" + eventTypeId + "\"],"
                        + "       \"marketCountries\":[\"" + countryCode + "\"]"
                        + "   }"
                        + "},"
                        + "\"id\":1"
                        + "}";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Application", properties.getAppKey());
        headers.set("X-Authentication", sessionToken);

        HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

        ResponseEntity<String> responseEntity;
        try {
            responseEntity = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );
        } catch (Exception e) {
            log.error("Error calling Betfair listCompetitions API", e);
            throw new BetfairApiException("Network or client error calling getCompetitionsByCountry", e);
        }

        HttpStatusCode status = responseEntity.getStatusCode();
        String body = responseEntity.getBody();
        log.debug("Betfair getCompetitionsByCountry response status: {}, body: {}", status, body);

        if (status != HttpStatus.OK) {
            throw new BetfairApiException("Betfair getCompetitionsByCountry failed with HTTP status " + status.value());
        }
        if (body == null || body.trim().isEmpty()) {
            throw new BetfairApiException("Betfair getCompetitionsByCountry returned empty response");
        }

        try {
            JsonNode root = objectMapper.readTree(body);

            // JSON-RPC error handling
            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode errorNode = root.get("error");
                String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
                String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
                throw new BetfairApiException(
                        "Betfair getCompetitionsByCountry returned error: " + message + " (code=" + code + ")"
                );
            }

            JsonNode resultNode = root.get("result");
            if (resultNode == null || !resultNode.isArray()) {
                throw new BetfairApiException("Betfair getCompetitionsByCountry response missing 'result' array");
            }

            java.util.List<CompetitionSummary> competitions = new java.util.ArrayList<>();

            /*
              Each element of result looks like:

              {
                "competition": { "id": "31", "name": "English Premier League" },
                "marketCount": 240
              }
            */
            for (JsonNode item : resultNode) {
                JsonNode compNode = item.get("competition");
                if (compNode == null || compNode.isNull()) {
                    continue;
                }

                String id = compNode.has("id") && !compNode.get("id").isNull()
                        ? compNode.get("id").asText()
                        : null;
                String name = compNode.has("name") && !compNode.get("name").isNull()
                        ? compNode.get("name").asText()
                        : null;

                int marketCount = item.has("marketCount") && !item.get("marketCount").isNull()
                        ? item.get("marketCount").asInt()
                        : 0;

                if (id != null && name != null) {
                    competitions.add(new CompetitionSummary(id, name, marketCount));
                }
            }

            return competitions;

        } catch (BetfairApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to parse Betfair getCompetitionsByCountry JSON response", e);
            throw new BetfairApiException("Failed to parse Betfair getCompetitionsByCountry JSON response", e);
        }
    }

	
	@Override
	public AccountBalance getBalance(String sessionToken) throws BetfairApiException {
		if (sessionToken == null || sessionToken.trim().isEmpty()) {
			throw new BetfairApiException("Session token must be provided for getBalance");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}

		final String url = "https://api.betfair.com/exchange/account/json-rpc/v1";

		// JSON-RPC request body for getAccountFunds
		String jsonRequest = "{"
				+ "\"jsonrpc\":\"2.0\","
				+ "\"method\":\"AccountAPING/v1.0/getAccountFunds\","
				+ "\"params\":{},"
				+ "\"id\":1"
				+ "}";

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.set("X-Application", properties.getAppKey());
		headers.set("X-Authentication", sessionToken);

		HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

		ResponseEntity<String> responseEntity;
		try {
			responseEntity = restTemplate.exchange(
					url,
					HttpMethod.POST,
					requestEntity,
					String.class
					);
		} catch (Exception e) {
			log.error("Error calling Betfair getAccountFunds API", e);
			throw new BetfairApiException("Network or client error calling getBalance", e);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair getBalance response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair getBalance failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair getBalance returned empty response");
		}

		try {
			JsonNode root = objectMapper.readTree(body);

			// JSON-RPC error block
			if (root.has("error") && !root.get("error").isNull()) {
				JsonNode errorNode = root.get("error");
				String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
				String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
				throw new BetfairApiException(
						"Betfair getBalance returned error: " + message + " (code=" + code + ")"
						);
			}

			JsonNode resultNode = root.get("result");
			if (resultNode == null || resultNode.isNull()) {
				throw new BetfairApiException("Betfair getBalance response missing 'result' node");
			}

			// Extract fields from result (use defaults of 0 if missing)
			BigDecimal availableToBetBalance = resultNode.hasNonNull("availableToBetBalance")
					? resultNode.get("availableToBetBalance").decimalValue()
							: BigDecimal.ZERO;

			BigDecimal exposure = resultNode.hasNonNull("exposure")
					? resultNode.get("exposure").decimalValue()
							: BigDecimal.ZERO;

			BigDecimal retainedCommission = resultNode.hasNonNull("retainedCommission")
					? resultNode.get("retainedCommission").decimalValue()
							: BigDecimal.ZERO;

			BigDecimal exposureLimit = resultNode.hasNonNull("exposureLimit")
					? resultNode.get("exposureLimit").decimalValue()
							: BigDecimal.ZERO;

			// Build and return the contract DTO from the interface
			return new AccountBalance(
					availableToBetBalance,
					exposure,
					retainedCommission,
					exposureLimit
					);

		} catch (BetfairApiException e) {
			// Re-throw our own exception untouched
			throw e;
		} catch (Exception e) {
			log.error("Failed to parse Betfair getBalance JSON response", e);
			throw new BetfairApiException("Failed to parse Betfair getBalance JSON response", e);
		}
	}

	@Override
	public java.util.List<MarketCountrySummary> getAllMarketCountries(String sessionToken,
			String eventTypeId) throws BetfairApiException {

		if (sessionToken == null || sessionToken.trim().isEmpty()) {
			throw new BetfairApiException("Session token must be provided for getAllMarketCountries");
		}
		if (eventTypeId == null || eventTypeId.trim().isEmpty()) {
			throw new BetfairApiException("eventTypeId must not be empty");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}

		final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

		/*
          JSON-RPC request → listCountries
          https://api.betfair.com/exchange/betting/json-rpc/v1

          Method: SportsAPING/v1.0/listCountries

          params:
          {
            "filter": {
              "eventTypeIds": [ "<eventTypeId>" ]
            }
          }
		 */
		String jsonRequest =
				"{"
						+ "\"jsonrpc\":\"2.0\","
						+ "\"method\":\"SportsAPING/v1.0/listCountries\","
						+ "\"params\":{"
						+ "   \"filter\":{"
						+ "       \"eventTypeIds\":[\"" + eventTypeId + "\"]"
						+ "   }"
						+ "},"
						+ "\"id\":1"
						+ "}";

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.set("X-Application", properties.getAppKey());
		headers.set("X-Authentication", sessionToken);

		HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

		ResponseEntity<String> responseEntity;
		try {
			responseEntity = restTemplate.exchange(
					url,
					HttpMethod.POST,
					requestEntity,
					String.class
					);
		} catch (Exception e) {
			log.error("Error calling Betfair listCountries API", e);
			throw new BetfairApiException("Network or client error calling getAllMarketCountries", e);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair getAllMarketCountries response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair getAllMarketCountries failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair getAllMarketCountries returned empty response");
		}

		try {
			JsonNode root = objectMapper.readTree(body);

			// JSON-RPC error handling
			if (root.has("error") && !root.get("error").isNull()) {
				JsonNode errorNode = root.get("error");
				String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
				String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
				throw new BetfairApiException(
						"Betfair getAllMarketCountries returned error: " + message + " (code=" + code + ")"
						);
			}

			JsonNode resultNode = root.get("result");
			if (resultNode == null || !resultNode.isArray()) {
				throw new BetfairApiException("Betfair getAllMarketCountries response missing 'result' array");
			}

			java.util.List<MarketCountrySummary> countries = new java.util.ArrayList<>();

			for (JsonNode item : resultNode) {
				String countryCode = item.has("countryCode") && !item.get("countryCode").isNull()
						? item.get("countryCode").asText()
								: null;
				int marketCount = item.has("marketCount") && !item.get("marketCount").isNull()
						? item.get("marketCount").asInt()
								: 0;

				countries.add(new MarketCountrySummary(countryCode, marketCount));
			}

			return countries;

		} catch (BetfairApiException e) {
			throw e;
		} catch (Exception e) {
			log.error("Failed to parse Betfair getAllMarketCountries JSON response", e);
			throw new BetfairApiException("Failed to parse Betfair getAllMarketCountries JSON response", e);
		}
	}


	@Override
	public AccountCountry getCountry(String sessionToken) throws BetfairApiException {
		if (sessionToken == null || sessionToken.trim().isEmpty()) {
			throw new BetfairApiException("Session token must be provided for getCountry");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}

		final String url = "https://api.betfair.com/exchange/account/json-rpc/v1";

		// JSON-RPC 2.0 body for getAccountDetails (where country, currency, locale come from)
		String jsonRequest = "{"
				+ "\"jsonrpc\":\"2.0\","
				+ "\"method\":\"AccountAPING/v1.0/getAccountDetails\","
				+ "\"params\":{},"
				+ "\"id\":1"
				+ "}";

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.set("X-Application", properties.getAppKey());
		headers.set("X-Authentication", sessionToken);

		HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

		ResponseEntity<String> responseEntity;

		try {
			responseEntity = restTemplate.exchange(
					url,
					HttpMethod.POST,
					requestEntity,
					String.class
					);
		} catch (Exception e) {
			log.error("Error calling Betfair getAccountDetails API", e);
			throw new BetfairApiException("Network or client error calling getCountry", e);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair getCountry response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair getCountry failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair getCountry returned empty response");
		}

		try {
			JsonNode root = objectMapper.readTree(body);

			// Check JSON-RPC error block
			if (root.has("error") && !root.get("error").isNull()) {
				JsonNode errorNode = root.get("error");
				String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
				String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
				throw new BetfairApiException(
						"Betfair getCountry returned error: " + message + " (code=" + code + ")"
						);
			}

			JsonNode resultNode = root.get("result");
			if (resultNode == null || resultNode.isNull()) {
				throw new BetfairApiException("Betfair getCountry response missing 'result' node");
			}

			// Extract 3 required fields (fallback to empty string if not present)
			String currencyCode = resultNode.has("currencyCode") && !resultNode.get("currencyCode").isNull()
					? resultNode.get("currencyCode").asText()
							: "";

			String countryCode = resultNode.has("countryCode") && !resultNode.get("countryCode").isNull()
					? resultNode.get("countryCode").asText()
							: "";

			String localeCode = resultNode.has("localeCode") && !resultNode.get("localeCode").isNull()
					? resultNode.get("localeCode").asText()
							: "";

			return new AccountCountry(currencyCode, countryCode, localeCode);

		} catch (BetfairApiException e) {
			throw e;
		} catch (Exception e) {
			log.error("Failed to parse Betfair getCountry JSON response", e);
			throw new BetfairApiException("Failed to parse Betfair getCountry JSON response", e);
		}
	}


	@Override
	public java.util.List<CountryMarket> getMarketsByCountry(String sessionToken,
			String eventTypeId,
			String countryCode) throws BetfairApiException {
		if (sessionToken == null || sessionToken.trim().isEmpty()) {
			throw new BetfairApiException("Session token must be provided for getMarketsByCountry");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}
		if (eventTypeId == null || eventTypeId.trim().isEmpty()) {
			throw new BetfairApiException("eventTypeId must not be empty");
		}
		if (countryCode == null || countryCode.trim().isEmpty()) {
			throw new BetfairApiException("countryCode must not be empty");
		}

		final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

		/*
          JSON-RPC request for listMarketCatalogue, filtered by:
          - eventTypeIds: sport (e.g. 1 = Soccer)
          - marketCountries: ISO 2-letter country code (e.g. GB)
		 */
		String jsonRequest =
				"{"
						+ "\"jsonrpc\":\"2.0\","
						+ "\"method\":\"SportsAPING/v1.0/listMarketCatalogue\","
						+ "\"params\":{"
						+ "   \"filter\":{"
						+ "       \"eventTypeIds\":[\"" + eventTypeId + "\"],"
						+ "       \"marketCountries\":[\"" + countryCode + "\"]"
						+ "   },"
						+ "   \"maxResults\":1000,"
						+ "   \"marketProjection\":[\"RUNNER_DESCRIPTION\", \"COMPETITION\"]"
						+ "},"
						+ "\"id\":1"
						+ "}";

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.set("X-Application", properties.getAppKey());
		headers.set("X-Authentication", sessionToken);

		HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

		ResponseEntity<String> responseEntity;
		try {
			responseEntity = restTemplate.exchange(
					url,
					HttpMethod.POST,
					requestEntity,
					String.class
					);
		} catch (Exception e) {
			log.error("Error calling Betfair listMarketCatalogue API for getMarketsByCountry", e);
			throw new BetfairApiException("Network or client error calling getMarketsByCountry", e);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair getMarketsByCountry response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair getMarketsByCountry failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair getMarketsByCountry returned empty response");
		}

		try {
			JsonNode root = objectMapper.readTree(body);

			// JSON-RPC error handling
			if (root.has("error") && !root.get("error").isNull()) {
				JsonNode errorNode = root.get("error");
				String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
				String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
				throw new BetfairApiException(
						"Betfair getMarketsByCountry returned error: " + message + " (code=" + code + ")"
						);
			}

			JsonNode resultNode = root.get("result");
			if (resultNode == null || !resultNode.isArray()) {
				throw new BetfairApiException("Betfair getMarketsByCountry did not return an array 'result'");
			}

			java.util.List<CountryMarket> countryMarkets = new java.util.ArrayList<>();

			for (JsonNode item : resultNode) {

				String marketId = item.has("marketId") ? item.get("marketId").asText() : null;
				String marketName = item.has("marketName") ? item.get("marketName").asText() : null;

				String competitionName = null;
				if (item.has("competition") && item.get("competition").has("name")) {
					competitionName = item.get("competition").get("name").asText();
				}

				java.util.List<Runner> runners = new java.util.ArrayList<>();
				if (item.has("runners") && item.get("runners").isArray()) {
					for (JsonNode r : item.get("runners")) {
						long selectionId = r.has("selectionId") ? r.get("selectionId").asLong() : 0L;
						String runnerName = r.has("runnerName") ? r.get("runnerName").asText() : null;
						runners.add(new Runner(selectionId, runnerName));
					}
				}

				CountryMarket cm = new CountryMarket(
						marketId,
						marketName,
						competitionName,
						countryCode,
						runners
						);

				countryMarkets.add(cm);
			}

			return countryMarkets;

		} catch (BetfairApiException e) {
			throw e;
		} catch (Exception e) {
			log.error("Failed to parse Betfair getMarketsByCountry JSON response", e);
			throw new BetfairApiException("Failed to parse Betfair getMarketsByCountry JSON response", e);
		}
	}

	@Override
	public List<AvailableBet> getAvailableBets(String sessionToken,
	                                           String marketId,
	                                           Instant startDate,
	                                           Instant endDate) throws BetfairApiException {
	    if (sessionToken == null || sessionToken.trim().isEmpty()) {
	        throw new BetfairApiException("Session token must be provided for getAvailableBets");
	    }
	    if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
	        throw new BetfairApiException("Betfair app key is not configured");
	    }
	    if (marketId == null || marketId.trim().isEmpty()) {
	        throw new BetfairApiException("marketId must not be empty");
	    }

	    final String bettingUrl = "https://api.betfair.com/exchange/betting/json-rpc/v1";

	    // ---------------------------------------------------------------------
	    // 1) First call listMarketCatalogue to get:
	    //    - selectionId -> runnerName mapping
	    //    - eventName (fixture, e.g. "Burnley v Chelsea")
	    // ---------------------------------------------------------------------
	    String catalogueRequest =
	            "{"
	                    + "\"jsonrpc\":\"2.0\","
	                    + "\"method\":\"SportsAPING/v1.0/listMarketCatalogue\","
	                    + "\"params\":{"
	                    + "   \"filter\":{"
	                    + "       \"marketIds\":[\"" + marketId + "\"]"
	                    + "   },"
	                    + "   \"maxResults\":1,"
	                    + "   \"marketProjection\":[\"RUNNER_DESCRIPTION\", \"EVENT\"]"
	                    + "},"
	                    + "\"id\":1"
	                    + "}";

	    HttpHeaders headers = new HttpHeaders();
	    headers.setContentType(MediaType.APPLICATION_JSON);
	    headers.set("X-Application", properties.getAppKey());
	    headers.set("X-Authentication", sessionToken);

	    HttpEntity<String> catalogueEntity = new HttpEntity<>(catalogueRequest, headers);

	    Map<Long, String> selectionIdToName = new HashMap<>();
	    String eventName = null;

	    try {
	        ResponseEntity<String> catResponse = restTemplate.exchange(
	                bettingUrl,
	                HttpMethod.POST,
	                catalogueEntity,
	                String.class
	        );

	        HttpStatusCode catStatus = catResponse.getStatusCode();
	        String catBody = catResponse.getBody();

	        if (!catStatus.is2xxSuccessful()) {
	            log.error("Non-2xx HTTP status from Betfair listMarketCatalogue (getAvailableBets): {} body={}", catStatus, catBody);
	            throw new BetfairApiException("Non-success HTTP status from Betfair listMarketCatalogue: " + catStatus);
	        }

	        JsonNode catRoot = objectMapper.readTree(catBody);

	        if (catRoot.has("error") && !catRoot.get("error").isNull()) {
	            JsonNode errorNode = catRoot.get("error");
	            String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
	            String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
	            throw new BetfairApiException(
	                    "Betfair listMarketCatalogue (getAvailableBets) returned error: " + message + " (code=" + code + ")"
	            );
	        }

	        JsonNode catResult = catRoot.get("result");
	        if (catResult != null && catResult.isArray() && catResult.size() > 0) {
	            JsonNode marketCat = catResult.get(0);

	            // Extract event name (fixture) if present
	            JsonNode eventNode = marketCat.get("event");
	            if (eventNode != null && eventNode.hasNonNull("name")) {
	                eventName = eventNode.get("name").asText();
	            }

	            JsonNode runnersNode = marketCat.get("runners");
	            if (runnersNode != null && runnersNode.isArray()) {
	                for (JsonNode r : runnersNode) {
	                    long selectionId = r.has("selectionId") ? r.get("selectionId").asLong() : 0L;
	                    String runnerName = r.has("runnerName") && !r.get("runnerName").isNull()
	                            ? r.get("runnerName").asText()
	                            : null;
	                    if (selectionId > 0 && runnerName != null) {
	                        selectionIdToName.put(selectionId, runnerName);
	                    }
	                }
	            }
	        }

	    } catch (BetfairApiException e) {
	        throw e;
	    } catch (Exception e) {
	        log.error("Failed to call or parse Betfair listMarketCatalogue (getAvailableBets)", e);
	        throw new BetfairApiException("Failed to call or parse Betfair listMarketCatalogue (getAvailableBets)", e);
	    }

	    // ---------------------------------------------------------------------
	    // 2) Then call listMarketBook for prices
	    // ---------------------------------------------------------------------
	    String bookRequest =
	            "{"
	                    + "\"jsonrpc\":\"2.0\","
	                    + "\"method\":\"SportsAPING/v1.0/listMarketBook\","
	                    + "\"params\":{"
	                    + "   \"marketIds\":[\"" + marketId + "\"],"
	                    + "   \"priceProjection\":{"
	                    + "       \"priceData\":[\"EX_BEST_OFFERS\"]"
	                    + "   }"
	                    + "},"
	                    + "\"id\":2"
	                    + "}";

	    HttpEntity<String> bookEntity = new HttpEntity<>(bookRequest, headers);

	    ResponseEntity<String> bookResponse;
	    try {
	        bookResponse = restTemplate.exchange(
	                bettingUrl,
	                HttpMethod.POST,
	                bookEntity,
	                String.class
	        );
	    } catch (Exception e) {
	        log.error("Error calling Betfair listMarketBook API for getAvailableBets", e);
	        throw new BetfairApiException("Network or client error calling getAvailableBets", e);
	    }

	    HttpStatusCode bookStatus = bookResponse.getStatusCode();
	    String bookBody = bookResponse.getBody();

	    if (!bookStatus.is2xxSuccessful()) {
	        log.error("Non-2xx HTTP status from Betfair getAvailableBets (listMarketBook): {} body={}", bookStatus, bookBody);
	        throw new BetfairApiException("Non-success HTTP status from Betfair getAvailableBets (listMarketBook): " + bookStatus);
	    }

	    try {
	        JsonNode root = objectMapper.readTree(bookBody);

	        // JSON-RPC error handling
	        if (root.has("error") && !root.get("error").isNull()) {
	            JsonNode errorNode = root.get("error");
	            String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
	            String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
	            throw new BetfairApiException(
	                    "Betfair getAvailableBets (listMarketBook) returned error: " + message + " (code=" + code + ")"
	            );
	        }

	        JsonNode resultNode = root.get("result");
	        if (resultNode == null || !resultNode.isArray()) {
	            throw new BetfairApiException("Betfair getAvailableBets did not return an array 'result'");
	        }

	        if (resultNode.size() == 0) {
	            // No MarketBook entries
	            return new ArrayList<>();
	        }

	        JsonNode marketNode = resultNode.get(0);
	        if (marketNode == null || marketNode.isNull()) {
	            return new ArrayList<>();
	        }

	        // Optional date filtering based on marketStartTime, if present and both dates provided
	        if (startDate != null && endDate != null
	                && marketNode.has("marketStartTime") && !marketNode.get("marketStartTime").isNull()) {

	            String startTimeText = marketNode.get("marketStartTime").asText();
	            try {
	                Instant marketStart = OffsetDateTime.parse(startTimeText).toInstant();
	                boolean before = marketStart.isBefore(startDate);
	                boolean after = marketStart.isAfter(endDate);

	                if (before || after) {
	                    // Outside requested range → no bets
	                    return new ArrayList<>();
	                }
	            } catch (DateTimeParseException e) {
	                log.warn("Unable to parse marketStartTime '{}' as OffsetDateTime", startTimeText, e);
	                // If we can't parse, we skip date filtering and just use what Betfair gave us
	            }
	        }

	        List<AvailableBet> bets = new ArrayList<>();

	        JsonNode runnersNode = marketNode.get("runners");
	        if (runnersNode == null || !runnersNode.isArray()) {
	            // No runners → no bets
	            return bets;
	        }

	        for (JsonNode runnerNode : runnersNode) {
	            long selectionId = runnerNode.has("selectionId")
	                    ? runnerNode.get("selectionId").asLong()
	                    : 0L;

	            // NEW: handicap per runner (important for Asian Handicap / line markets)
	            Double handicap = null;
	            if (runnerNode.has("handicap") && !runnerNode.get("handicap").isNull()) {
	                handicap = runnerNode.get("handicap").asDouble();
	            }

	            // Look up runnerName from the catalogue call
	            String runnerName = selectionIdToName.get(selectionId);

	            JsonNode exNode = runnerNode.get("ex");

	            List<AvailableBet.PriceSize> availableToBack = new ArrayList<>();
	            List<AvailableBet.PriceSize> availableToLay = new ArrayList<>();

	            if (exNode != null && !exNode.isNull()) {
	                JsonNode backNode = exNode.get("availableToBack");
	                if (backNode != null && backNode.isArray()) {
	                    for (JsonNode ps : backNode) {
	                        double price = ps.has("price") ? ps.get("price").asDouble() : 0.0;
	                        double size  = ps.has("size")  ? ps.get("size").asDouble()  : 0.0;
	                        availableToBack.add(new AvailableBet.PriceSize(price, size));
	                    }
	                }

	                JsonNode layNode = exNode.get("availableToLay");
	                if (layNode != null && layNode.isArray()) {
	                    for (JsonNode ps : layNode) {
	                        double price = ps.has("price") ? ps.get("price").asDouble() : 0.0;
	                        double size  = ps.has("size")  ? ps.get("size").asDouble()  : 0.0;
	                        availableToLay.add(new AvailableBet.PriceSize(price, size));
	                    }
	                }
	            }

	            AvailableBet bet = new AvailableBet();
	            bet.setMarketId(marketId);
	            bet.setEventName(eventName);          // full fixture name
	            bet.setSelectionId(selectionId);
	            bet.setRunnerName(runnerName);        // may be null if not found
	            bet.setHandicap(handicap);            // NEW: line / handicap, may be null for non-handicap markets
	            bet.setAvailableToBack(availableToBack);
	            bet.setAvailableToLay(availableToLay);

	            bets.add(bet);
	        }

	        return bets;

	    } catch (BetfairApiException e) {
	        throw e;
	    } catch (Exception e) {
	        log.error("Failed to parse Betfair getAvailableBets JSON response. Body was: {}", bookBody, e);
	        throw new BetfairApiException("Failed to parse Betfair getAvailableBets JSON response", e);
	    }
	}


    @Override
    public java.util.List<CountryMarket> getMarketsByCompetition(String sessionToken,
                                                                 String eventTypeId,
                                                                 String competitionId) throws BetfairApiException {
        if (sessionToken == null || sessionToken.trim().isEmpty()) {
            throw new BetfairApiException("Session token must be provided for getMarketsByCompetition");
        }
        if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
            throw new BetfairApiException("Betfair app key is not configured");
        }
        if (eventTypeId == null || eventTypeId.trim().isEmpty()) {
            throw new BetfairApiException("eventTypeId must not be empty");
        }
        if (competitionId == null || competitionId.trim().isEmpty()) {
            throw new BetfairApiException("competitionId must not be empty");
        }

        final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

        /*
          JSON-RPC request

          {
            "jsonrpc": "2.0",
            "method": "SportsAPING/v1.0/listMarketCatalogue",
            "params": {
              "filter": {
                "eventTypeIds": [ "<eventTypeId>" ],
                "competitionIds": [ "<competitionId>" ]
              },
              "maxResults": 1000,
              "marketProjection": [ "RUNNER_DESCRIPTION", "COMPETITION", "EVENT" ]
            },
            "id": 1
          }
         */
        String jsonRequest =
                "{"
                        + "\"jsonrpc\":\"2.0\","
                        + "\"method\":\"SportsAPING/v1.0/listMarketCatalogue\","
                        + "\"params\":{"
                        + "   \"filter\":{"
                        + "       \"eventTypeIds\":[\"" + eventTypeId + "\"],"
                        + "       \"competitionIds\":[\"" + competitionId + "\"]"
                        + "   },"
                        + "   \"maxResults\":1000,"
                        + "   \"marketProjection\":[\"RUNNER_DESCRIPTION\", \"COMPETITION\", \"EVENT\"]"
                        + "},"
                        + "\"id\":1"
                        + "}";

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Application", properties.getAppKey());
        headers.set("X-Authentication", sessionToken);

        HttpEntity<String> requestEntity = new HttpEntity<>(jsonRequest, headers);

        ResponseEntity<String> responseEntity;
        try {
            responseEntity = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    requestEntity,
                    String.class
            );
        } catch (Exception e) {
            log.error("Error calling Betfair listMarketCatalogue API for getMarketsByCompetition", e);
            throw new BetfairApiException("Network or client error calling getMarketsByCompetition", e);
        }

        HttpStatusCode status = responseEntity.getStatusCode();
        String body = responseEntity.getBody();

        if (!status.is2xxSuccessful()) {
            log.error("Non-2xx HTTP status from Betfair getMarketsByCompetition: {} body={}", status, body);
            throw new BetfairApiException("Non-success HTTP status from Betfair getMarketsByCompetition: " + status);
        }

        try {
            JsonNode root = objectMapper.readTree(body);

            // JSON-RPC error handling
            if (root.has("error") && !root.get("error").isNull()) {
                JsonNode errorNode = root.get("error");
                String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
                String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
                throw new BetfairApiException(
                        "Betfair getMarketsByCompetition returned error: " + message + " (code=" + code + ")"
                );
            }

            JsonNode resultNode = root.get("result");
            if (resultNode == null || !resultNode.isArray()) {
                throw new BetfairApiException("Betfair getMarketsByCompetition did not return an array 'result'");
            }

            java.util.List<CountryMarket> countryMarkets = new java.util.ArrayList<>();

            for (JsonNode item : resultNode) {

                String marketId = item.has("marketId") ? item.get("marketId").asText() : null;
                String marketName = item.has("marketName") ? item.get("marketName").asText() : null;

                String competitionName = null;
                if (item.has("competition") && item.get("competition").has("name")) {
                    competitionName = item.get("competition").get("name").asText();
                }

                // derive countryCode from the event if present
                String countryCode = null;
                if (item.has("event") && item.get("event").has("countryCode")) {
                    countryCode = item.get("event").get("countryCode").asText();
                }

                java.util.List<Runner> runners = new java.util.ArrayList<>();
                if (item.has("runners") && item.get("runners").isArray()) {
                    for (JsonNode r : item.get("runners")) {
                        long selectionId = r.has("selectionId") ? r.get("selectionId").asLong() : 0L;
                        String runnerName = r.has("runnerName") ? r.get("runnerName").asText() : null;
                        runners.add(new Runner(selectionId, runnerName));
                    }
                }

                CountryMarket cm = new CountryMarket(
                        marketId,
                        marketName,
                        competitionName,
                        countryCode,
                        runners
                );

                countryMarkets.add(cm);
            }

            return countryMarkets;

        } catch (BetfairApiException e) {
            throw e;
        } catch (Exception e) {
            log.error("Failed to parse Betfair getMarketsByCompetition JSON response", e);
            throw new BetfairApiException("Failed to parse Betfair getMarketsByCompetition JSON response", e);
        }
    }


	@Override
	public PlaceBetResult placeBet(String sessionToken, PlaceBetRequest request) throws BetfairApiException {

		if (sessionToken == null || sessionToken.trim().isEmpty()) {
			throw new BetfairApiException("Session token must be provided for placeBet");
		}
		if (properties.getAppKey() == null || properties.getAppKey().isEmpty()) {
			throw new BetfairApiException("Betfair app key is not configured");
		}
		if (request == null) {
			throw new BetfairApiException("PlaceBetRequest must not be null");
		}
		if (request.getMarketId() == null || request.getMarketId().trim().isEmpty()) {
			throw new BetfairApiException("PlaceBetRequest.marketId must not be empty");
		}

		final String url = "https://api.betfair.com/exchange/betting/json-rpc/v1";

		// Map enums to Betfair string values
		String side = request.getSide().name(); // BACK or LAY, matches Betfair
		String persistenceType = request.getPersistenceType().name(); // LAPSE/PERSIST/MARKET_ON_CLOSE

		/*
          JSON-RPC request for placeOrders, single LIMIT order.
          We build a small JSON string directly to avoid extra DTOs.
		 */
		StringBuilder sb = new StringBuilder();
		sb.append("{")
		.append("\"jsonrpc\":\"2.0\",")
		.append("\"method\":\"SportsAPING/v1.0/placeOrders\",")
		.append("\"params\":{")
		.append("\"marketId\":\"").append(request.getMarketId()).append("\",")
		.append("\"instructions\":[{")
		.append("\"selectionId\":").append(request.getSelectionId()).append(",")
		.append("\"side\":\"").append(side).append("\",")
		.append("\"orderType\":\"LIMIT\",")
		.append("\"limitOrder\":{")
		.append("\"size\":").append(request.getSize()).append(",")
		.append("\"price\":").append(request.getPrice()).append(",")
		.append("\"persistenceType\":\"").append(persistenceType).append("\"")
		.append("}")
		.append("}]")
		.append("},")
		.append("\"id\":1")
		.append("}");

		String jsonRequest = sb.toString();

		HttpHeaders headers = new HttpHeaders();
		headers.setContentType(MediaType.APPLICATION_JSON);
		headers.set("X-Application", properties.getAppKey());
		headers.set("X-Authentication", sessionToken);

		HttpEntity<String> httpEntity = new HttpEntity<>(jsonRequest, headers);

		ResponseEntity<String> responseEntity;
		try {
			responseEntity = restTemplate.exchange(
					url,
					HttpMethod.POST,
					httpEntity,
					String.class
					);
		} catch (Exception e) {
			log.error("Error calling Betfair placeOrders API", e);
			throw new BetfairApiException("Network or client error calling placeBet", e);
		}

		HttpStatusCode status = responseEntity.getStatusCode();
		String body = responseEntity.getBody();
		log.debug("Betfair placeBet response status: {}, body: {}", status, body);

		if (status != HttpStatus.OK) {
			throw new BetfairApiException("Betfair placeBet failed with HTTP status " + status.value());
		}
		if (body == null || body.trim().isEmpty()) {
			throw new BetfairApiException("Betfair placeBet returned empty response");
		}

		try {
			JsonNode root = objectMapper.readTree(body);

			// Top-level JSON-RPC error
			if (root.has("error") && !root.get("error").isNull()) {
				JsonNode errorNode = root.get("error");
				String message = errorNode.has("message") ? errorNode.get("message").asText() : "Unknown error";
				String code = errorNode.has("code") ? errorNode.get("code").asText() : "UNKNOWN";
				throw new BetfairApiException(
						"Betfair placeBet returned error: " + message + " (code=" + code + ")"
						);
			}

			JsonNode resultNode = root.get("result");
			if (resultNode == null || resultNode.isNull()) {
				throw new BetfairApiException("Betfair placeBet response missing 'result' node");
			}

			JsonNode instructionReports = resultNode.get("instructionReports");
			if (instructionReports == null || !instructionReports.isArray() || instructionReports.size() == 0) {
				throw new BetfairApiException("Betfair placeBet response missing 'instructionReports'");
			}

			JsonNode report = instructionReports.get(0);

			String betId = null;
			if (report.has("betId") && !report.get("betId").isNull()) {
				betId = report.get("betId").asText();
			}

			String statusStr = report.has("status") && !report.get("status").isNull()
					? report.get("status").asText()
							: "FAILURE";

			PlaceBetResult.BetStatus betStatus;
			if ("SUCCESS".equalsIgnoreCase(statusStr)) {
				betStatus = PlaceBetResult.BetStatus.SUCCESS;
			} else if ("TIMEOUT".equalsIgnoreCase(statusStr)) {
				betStatus = PlaceBetResult.BetStatus.TIMEOUT;
			} else {
				betStatus = PlaceBetResult.BetStatus.FAILURE;
			}

			String errorCode = null;
			if (report.has("errorCode") && !report.get("errorCode").isNull()) {
				errorCode = report.get("errorCode").asText();
			}

			BigDecimal sizeMatched = BigDecimal.ZERO;
			BigDecimal avgPriceMatched = BigDecimal.ZERO;

			JsonNode instructionNode = report.get("instruction");
			JsonNode sizeMatchedNode = report.get("sizeMatched");
			JsonNode priceMatchedNode = report.get("averagePriceMatched");

			if (sizeMatchedNode != null && !sizeMatchedNode.isNull()) {
				sizeMatched = sizeMatchedNode.decimalValue();
			}
			if (priceMatchedNode != null && !priceMatchedNode.isNull()) {
				avgPriceMatched = priceMatchedNode.decimalValue();
			}

			// Build and return our contract DTO
			return new PlaceBetResult(
					betId,
					betStatus,
					errorCode,
					sizeMatched,
					avgPriceMatched
					);

		} catch (BetfairApiException e) {
			throw e;
		} catch (Exception e) {
			log.error("Failed to parse Betfair placeBet JSON response", e);
			throw new BetfairApiException("Failed to parse Betfair placeBet JSON response", e);
		}
	}
}
