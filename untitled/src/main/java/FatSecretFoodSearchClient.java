package fatsecretapi;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * FatSecret Food Search client for BASIC-level tokens.
 * Uses foods.search.v1 (GET) — the only supported endpoint for Basic apps.
 */
public class FatSecretFoodSearchClient {

    private static final String SEARCH_URL =
            "https://platform.fatsecret.com/rest/foods/search/v1";

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final String accessToken;

    /**
     * @param accessToken OAuth2 Bearer token with "basic" scope.
     */
    public FatSecretFoodSearchClient(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token must be non-empty.");
        }
        this.accessToken = accessToken;
    }

    /**
     * Searches for foods using the Basic (v1) endpoint.
     *
     * @param query      search term (e.g., "chicken breast")
     * @param pageNumber 0-based index (0 = first page)
     * @param maxResults number of results to return (1–50)
     */
    public List<FoodSummary> searchFoods(String query, int pageNumber, int maxResults)
            throws IOException, InterruptedException {

        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("Search query cannot be blank.");
        }

        StringBuilder url = new StringBuilder(SEARCH_URL);
        url.append("?format=json");
        url.append("&page_number=").append(pageNumber);
        url.append("&max_results=").append(maxResults);
        url.append("&search_expression=")
                .append(URLEncoder.encode(query, StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url.toString()))
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        System.out.println("HTTP Status: " + response.statusCode());
        System.out.println("Response Headers: " + response.headers().map());

        if (response.statusCode() != 200) {
            System.out.println("Response Body: " + response.body());
            throw new IOException("foods.search.v1 failed: HTTP " + response.statusCode());
        }

        System.out.println("Raw JSON Response: " + response.body());

        return parseFoodSearchResponse(response.body());
    }

    /**
     * Parses foods.search.v1 JSON response.
     * Example:
     * {
     *   "foods": {
     *     "max_results": "5",
     *     "food": [
     *       { "food_id": "123", "food_name": "Apple", "food_description": "Per 100g - Calories: 52..." },
     *       { ... }
     *     ]
     *   }
     * }
     */
    private List<FoodSummary> parseFoodSearchResponse(String json) {
        List<FoodSummary> list = new ArrayList<>();
        JSONObject root = new JSONObject(json);

        if (!root.has("foods")) {
            System.out.println("No 'foods' field in response.");
            return list;
        }

        JSONObject foods = root.getJSONObject("foods");
        Object foodNode = foods.opt("food");

        if (foodNode == null) return list;

        JSONArray foodArray;
        if (foodNode instanceof JSONArray) {
            foodArray = (JSONArray) foodNode;
        } else {
            foodArray = new JSONArray();
            foodArray.put(foodNode);
        }

        for (int i = 0; i < foodArray.length(); i++) {
            JSONObject f = foodArray.getJSONObject(i);
            long foodId = f.optLong("food_id", -1);
            String name = f.optString("food_name", "");
            String type = f.optString("food_type", "");
            String description = f.optString("food_description", "");
            String brand = f.optString("brand_name", null);
            String url = f.optString("food_url", null);

            list.add(new FoodSummary(foodId, name, brand, type, description, url));
        }

        return list;
    }

    /**
     * Simple data object for displaying search results.
     */
    public static class FoodSummary {
        public final long foodId;
        public final String name;
        public final String brandName;
        public final String foodType;
        public final String description;
        public final String foodUrl;

        public FoodSummary(long foodId, String name, String brandName,
                           String foodType, String description, String foodUrl) {
            this.foodId = foodId;
            this.name = name;
            this.brandName = brandName;
            this.foodType = foodType;
            this.description = description;
            this.foodUrl = foodUrl;
        }

        @Override
        public String toString() {
            return "FoodSummary{" +
                    "foodId=" + foodId +
                    ", name='" + name + '\'' +
                    (brandName != null ? ", brand='" + brandName + '\'' : "") +
                    (foodType != null ? ", type='" + foodType + '\'' : "") +
                    (description != null ? ", desc='" + description + '\'' : "") +
                    '}';
        }
    }

    /**
     * Demo main: paste your Basic access token and try a search.
     */
    public static void main(String[] args) {
        // 1️⃣ Paste your BASIC access token here
        String accessToken = "eyJhbGciOiJSUzI1NiIsImtpZCI6Ijk0Q0NGMUU4RTI4RUM3RkM4QTc2RTcyNTM4M0E4RjM0OUU3MUUzRjAiLCJ0eXAiOiJhdCtqd3QiLCJ4NXQiOiJsTXp4Nk9LT3hfeUtkdWNsT0RxUE5KNXg0X0EifQ.eyJuYmYiOjE3NjI0ODQyNjcsImV4cCI6MTc2MjU3MDY2NywiaXNzIjoiaHR0cHM6Ly9vYXV0aC5mYXRzZWNyZXQuY29tIiwiYXVkIjoiYmFzaWMiLCJjbGllbnRfaWQiOiI5ZWYzN2QzNzVhZDM0ZDcxYTJlMWYwNzAzZDc5YzkzYyIsInNjb3BlIjpbImJhc2ljIl19.Xaxtra-Wn-zeCxjKKAWUIYnPZ6YmL5VjHNBcvC1ReLH9oQ17gzdAYPwln3EnojpA9oj4t7LGfRyvF7d7pB0TpY8RZoMlOTrgMGd7b0j0VyZtQI4CFkvPRCfNOGqhElJBhDS6oMcd5wDVHGOA5jevM4lSCqmMnBN3FcH6TNdzRhzdpudwMGXUWhRNbhKRYSTq0ns-CYSdgtTZ4QJWG460ujvBoDpCHdcYWUuc0LWFbU7UN0vbqZV17GTTjYcLuTjd76Q1yF2mFNQSzxczbhuY9_-GkXIaN4WU8C-HN849UvwPMtmnHdWHqznEkIlNG-mHR2S18s7NIUXmz8FL2Xxpv913zhvkwqgPEh4uzo4FTOVPQvWmwZykNiURravrj9EmIMBd48B9H1wtRS44-9GXdD00EvTCzLmdr4UwEnDLy_HjEVYt0Bmw4MvnjV8gRzqOLoPVmZ4JGV9BhFDD0FG4PeFcwvuLmew-wzKMJ8hrNRsO5UQUIyWOGAXk8UKjDVBt0qSOsIhknFlmwe6u-UjGzrFO8kA8JUxtFBBQDkoSsE-VbeZoUx-8xw0TzWSDMAG3j1yFgsFLg2vG72tuUSGxUPaD7STY_-NUES0xkmXxH7DN60VxhV6Muvm4ToS3D8Cp04Q7AkxoSI3GM5-2b6YuNLlKQdcCYzFZwQqgD4dMSm0";

        // 2️⃣ Create client
        FatSecretFoodSearchClient client = new FatSecretFoodSearchClient(accessToken);

        // 3️⃣ Search for foods
        String query = "banana";
        int pageNumber = 0;
        int maxResults = 5;

        try {
            List<FoodSummary> foods =
                    client.searchFoods(query, pageNumber, maxResults);

            System.out.println("\nFound " + foods.size() + " foods:");
            int i = 1;
            for (FoodSummary f : foods) {
                System.out.println(i++ + ". " + f);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
