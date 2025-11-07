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
 * Calls FatSecret foods.search v4 to search for foods and return
 * basic nutritional info for each result.
 *
 * Docs: https://platform.fatsecret.com/docs/v4/foods.search
 */
public class FatSecretFoodSearchClient {

    private static final String SEARCH_URL = "https://platform.fatsecret.com/rest/foods/search/v4";

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final String accessToken;

    /**
     * @param accessToken OAuth2 access token with "premier" scope.
     */
    public FatSecretFoodSearchClient(String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("Access token must be non-empty.");
        }
        this.accessToken = accessToken;
    }

    /**
     * Search for foods by name and return a list of summarized results.
     *
     * @param query       Search text (e.g. "chicken breast")
     * @param pageNumber  Zero-based page index (0 = first page)
     * @param maxResults  Max results per page (1–50)
     */
    public List<FoodSummary> searchFoods(String query, int pageNumber, int maxResults)
            throws IOException, InterruptedException {

        if (maxResults <= 0 || maxResults > 50) {
            throw new IllegalArgumentException("maxResults must be between 1 and 50.");
        }

        StringBuilder url = new StringBuilder(SEARCH_URL);
        url.append("?format=json"); // ask for JSON instead of XML
        url.append("&page_number=").append(pageNumber);
        url.append("&max_results=").append(maxResults);

        if (query != null && !query.isBlank()) {
            url.append("&search_expression=")
                    .append(URLEncoder.encode(query, StandardCharsets.UTF_8));
        }

        // Optional flags – harmless if your account doesn't have those extras
        url.append("&include_sub_categories=true");
        url.append("&include_food_attributes=true");
        url.append("&flag_default_serving=true");

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(url.toString()))
                .header("Authorization", "Bearer " + accessToken)
                .header("Accept", "application/json")
                .GET()
                .build();

        HttpResponse<String> response =
                httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("foods.search failed: HTTP " + response.statusCode()
                    + " Body: " + response.body());
        }

        return parseFoodSearchResponse(response.body());
    }

    /**
     * Parse FatSecret foods.search JSON into a list of FoodSummary objects.
     *
     * Typical structure (v2/v3/v4 are similar):
     *
     * {
     *   "foods_search": {
     *     "max_results": "10",
     *     "page_number": "0",
     *     "results": {
     *       "food": [ { ... }, { ... } ]
     *     }
     *   }
     * }
     */
    private List<FoodSummary> parseFoodSearchResponse(String json) {
        List<FoodSummary> list = new ArrayList<>();

        JSONObject root = new JSONObject(json);
        if (!root.has("foods_search")) {
            return list; // empty
        }

        JSONObject foodsSearch = root.getJSONObject("foods_search");
        JSONObject results = foodsSearch.optJSONObject("results");
        if (results == null || !results.has("food")) {
            return list;
        }

        Object foodNode = results.get("food");
        JSONArray foodsArray;

        // FatSecret sometimes returns a single object instead of an array
        if (foodNode instanceof JSONArray) {
            foodsArray = (JSONArray) foodNode;
        } else {
            foodsArray = new JSONArray();
            foodsArray.put(foodNode);
        }

        for (int i = 0; i < foodsArray.length(); i++) {
            JSONObject food = foodsArray.getJSONObject(i);

            long foodId = food.optLong("food_id", -1);
            String foodName = food.optString("food_name", "");
            String foodType = food.optString("food_type", "");
            String brandName = food.optString("brand_name", null);
            String foodUrl = food.optString("food_url", null);

            // Grab a serving to show its nutrition (default serving if flagged, else first)
            JSONObject serving = pickServing(food.optJSONObject("servings"));

            Double calories = null;
            Double protein = null;
            Double fat = null;
            Double carbs = null;
            String servingDescription = null;

            if (serving != null) {
                servingDescription = serving.optString("serving_description", null);
                calories = parseDoubleOrNull(serving.optString("calories", null));
                protein = parseDoubleOrNull(serving.optString("protein", null));
                fat = parseDoubleOrNull(serving.optString("fat", null));
                carbs = parseDoubleOrNull(serving.optString("carbohydrate", null));
            }

            FoodSummary summary = new FoodSummary(
                    foodId,
                    foodName,
                    brandName,
                    foodType,
                    foodUrl,
                    servingDescription,
                    calories,
                    protein,
                    fat,
                    carbs
            );

            list.add(summary);
        }

        return list;
    }

    /**
     * Pick a serving from the "servings" object:
     * - Prefer the one with is_default == "1"
     * - Fallback to the first serving.
     */
    private JSONObject pickServing(JSONObject servingsWrapper) {
        if (servingsWrapper == null || !servingsWrapper.has("serving")) {
            return null;
        }

        Object servingNode = servingsWrapper.get("serving");
        JSONArray servingArray;

        if (servingNode instanceof JSONArray) {
            servingArray = (JSONArray) servingNode;
        } else {
            servingArray = new JSONArray();
            servingArray.put(servingNode);
        }

        // Try to find default serving
        JSONObject first = null;
        for (int i = 0; i < servingArray.length(); i++) {
            JSONObject s = servingArray.getJSONObject(i);
            if (first == null) {
                first = s;
            }
            String isDefault = s.optString("is_default", "0");
            if ("1".equals(isDefault)) {
                return s;
            }
        }
        return first;
    }

    private Double parseDoubleOrNull(String s) {
        if (s == null || s.isBlank()) return null;
        try {
            return Double.parseDouble(s);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Simple DTO with enough info for the user to pick a specific food.
     */
    public static class FoodSummary {
        public final long foodId;
        public final String name;
        public final String brandName;
        public final String foodType;
        public final String foodUrl;

        public final String servingDescription;
        public final Double calories;
        public final Double protein;
        public final Double fat;
        public final Double carbs;

        public FoodSummary(long foodId,
                           String name,
                           String brandName,
                           String foodType,
                           String foodUrl,
                           String servingDescription,
                           Double calories,
                           Double protein,
                           Double fat,
                           Double carbs) {
            this.foodId = foodId;
            this.name = name;
            this.brandName = brandName;
            this.foodType = foodType;
            this.foodUrl = foodUrl;
            this.servingDescription = servingDescription;
            this.calories = calories;
            this.protein = protein;
            this.fat = fat;
            this.carbs = carbs;
        }

        @Override
        public String toString() {
            StringBuilder sb = new StringBuilder();
            sb.append("FoodSummary{")
                    .append("foodId=").append(foodId)
                    .append(", name='").append(name).append('\'');

            if (brandName != null && !brandName.isBlank()) {
                sb.append(", brand='").append(brandName).append('\'');
            }

            sb.append(", type='").append(foodType).append('\'');

            if (servingDescription != null) {
                sb.append(", serving='").append(servingDescription).append('\'');
            }

            if (calories != null) {
                sb.append(", kcal=").append(calories);
            }
            if (protein != null) {
                sb.append(", protein=").append(protein).append(" g");
            }
            if (fat != null) {
                sb.append(", fat=").append(fat).append(" g");
            }
            if (carbs != null) {
                sb.append(", carbs=").append(carbs).append(" g");
            }

            sb.append('}');
            return sb.toString();
        }
    }

    // Demo main: wire it up with your existing token fetcher
    public static void main(String[] args) {
        try {
            // 1) Get an access token (you already have this class)
            FatSecretOAuthTokenFetcher tokenFetcher =
                    new FatSecretOAuthTokenFetcher("YOUR_CLIENT_ID", "YOUR_CLIENT_SECRET");
            String accessToken = tokenFetcher.getAccessTokenRaw("premier");
            // If getAccessTokenRaw returns raw JSON, you’d parse out the token, or
            // alternately add a helper that returns just the token string.

            // For now, assume you already have the raw Bearer token string:
            // String accessToken = "eyJhbGciOi...";

            // 2) Use the token to search for foods
            FatSecretFoodSearchClient searchClient =
                    new FatSecretFoodSearchClient(accessToken);

            List<FoodSummary> results =
                    searchClient.searchFoods("chicken breast", 0, 5);

            System.out.println("Found " + results.size() + " foods:");
            int index = 1;
            for (FoodSummary fs : results) {
                System.out.println(index++ + ". " + fs);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}
