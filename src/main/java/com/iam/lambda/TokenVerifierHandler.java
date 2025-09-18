package com.iam.lambda;

import com.amazonaws.services.dynamodbv2.AmazonDynamoDB;
import com.amazonaws.services.dynamodbv2.AmazonDynamoDBClientBuilder;
import com.amazonaws.services.dynamodbv2.document.DynamoDB;
import com.amazonaws.services.dynamodbv2.document.Item;
import com.amazonaws.services.dynamodbv2.document.Table;
import com.amazonaws.services.dynamodbv2.document.spec.GetItemSpec;
import com.amazonaws.services.lambda.runtime.Context;
import com.amazonaws.services.lambda.runtime.RequestHandler;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyRequestEvent;
import com.amazonaws.services.lambda.runtime.events.APIGatewayProxyResponseEvent;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

public class TokenVerifierHandler implements RequestHandler<APIGatewayProxyRequestEvent, APIGatewayProxyResponseEvent> {

    private static final String JWT_SECRET = System.getenv("JWT_SECRET");
    private static final String REVOCATIONS_TABLE = System.getenv("REVOCATIONS_TABLE");
    private static final String AWS_REGION = System.getenv("AWS_REGION");
    
    private final AmazonDynamoDB dynamoDBClient;
    private final DynamoDB dynamoDB;
    private final ObjectMapper objectMapper;

    public TokenVerifierHandler() {
        this.dynamoDBClient = AmazonDynamoDBClientBuilder.standard()
                .withRegion(AWS_REGION != null ? AWS_REGION : "us-east-1")
                .build();
        this.dynamoDB = new DynamoDB(dynamoDBClient);
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public APIGatewayProxyResponseEvent handleRequest(APIGatewayProxyRequestEvent input, Context context) {
        APIGatewayProxyResponseEvent response = new APIGatewayProxyResponseEvent();
        Map<String, String> headers = new HashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("Access-Control-Allow-Origin", "*");
        response.setHeaders(headers);

        try {
            String token = extractToken(input);
            
            if (token == null || token.isEmpty()) {
                return createErrorResponse(response, 401, "Missing or invalid token");
            }

            // Check if token is revoked
            if (isTokenRevoked(token)) {
                return createErrorResponse(response, 401, "Token has been revoked");
            }

            // Verify token
            Claims claims = verifyToken(token);
            
            Map<String, Object> responseBody = new HashMap<>();
            responseBody.put("valid", true);
            responseBody.put("username", claims.getSubject());
            responseBody.put("userId", claims.get("userId"));
            responseBody.put("permissions", claims.get("permissions"));
            responseBody.put("permissionGroups", claims.get("permissionGroups"));

            response.setStatusCode(200);
            response.setBody(objectMapper.writeValueAsString(responseBody));

        } catch (Exception e) {
            context.getLogger().log("Error verifying token: " + e.getMessage());
            return createErrorResponse(response, 401, "Token verification failed: " + e.getMessage());
        }

        return response;
    }

    private String extractToken(APIGatewayProxyRequestEvent input) {
        // Try to get token from Authorization header
        Map<String, String> headers = input.getHeaders();
        if (headers != null) {
            String authHeader = headers.get("Authorization");
            if (authHeader != null && authHeader.startsWith("Bearer ")) {
                return authHeader.substring(7);
            }
        }

        // Try to get token from query parameters
        Map<String, String> queryParams = input.getQueryStringParameters();
        if (queryParams != null && queryParams.containsKey("token")) {
            return queryParams.get("token");
        }

        return null;
    }

    private boolean isTokenRevoked(String token) {
        if (REVOCATIONS_TABLE == null) {
            return false;
        }

        try {
            Table table = dynamoDB.getTable(REVOCATIONS_TABLE);
            String tokenId = String.valueOf(token.hashCode());
            
            GetItemSpec spec = new GetItemSpec()
                    .withPrimaryKey("tokenId", tokenId);
            
            Item item = table.getItem(spec);
            return item != null;
        } catch (Exception e) {
            return false;
        }
    }

    private Claims verifyToken(String token) {
        if (JWT_SECRET == null || JWT_SECRET.isEmpty()) {
            throw new IllegalArgumentException("JWT_SECRET not configured");
        }

        SecretKey signingKey = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));

        return Jwts.parser()
                .verifyWith(signingKey)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private APIGatewayProxyResponseEvent createErrorResponse(
            APIGatewayProxyResponseEvent response, int statusCode, String message) {
        try {
            Map<String, Object> errorBody = new HashMap<>();
            errorBody.put("valid", false);
            errorBody.put("error", message);
            
            response.setStatusCode(statusCode);
            response.setBody(objectMapper.writeValueAsString(errorBody));
        } catch (Exception e) {
            response.setStatusCode(500);
            response.setBody("{\"error\":\"Internal server error\"}");
        }
        return response;
    }
}

