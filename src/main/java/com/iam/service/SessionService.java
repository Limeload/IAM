package com.iam.service;

import com.amazonaws.services.dynamodbv2.AmazonDynamoDB;
import com.amazonaws.services.dynamodbv2.document.DynamoDB;
import com.amazonaws.services.dynamodbv2.document.Item;
import com.amazonaws.services.dynamodbv2.document.Table;
import com.amazonaws.services.dynamodbv2.document.spec.GetItemSpec;
import com.amazonaws.services.dynamodbv2.document.spec.PutItemSpec;
import com.amazonaws.services.dynamodbv2.model.AttributeDefinition;
import com.amazonaws.services.dynamodbv2.model.CreateTableRequest;
import com.amazonaws.services.dynamodbv2.model.KeySchemaElement;
import com.amazonaws.services.dynamodbv2.model.KeyType;
import com.amazonaws.services.dynamodbv2.model.ProvisionedThroughput;
import com.amazonaws.services.dynamodbv2.model.ResourceNotFoundException;
import com.amazonaws.services.dynamodbv2.model.ScalarAttributeType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

@Service
@Slf4j
public class SessionService {

    private final AmazonDynamoDB amazonDynamoDB;
    private final DynamoDB dynamoDB;

    @Value("${aws.dynamodb.table.sessions}")
    private String sessionsTableName;

    @Value("${aws.dynamodb.table.revocations}")
    private String revocationsTableName;

    public SessionService(AmazonDynamoDB amazonDynamoDB) {
        this.amazonDynamoDB = amazonDynamoDB;
        this.dynamoDB = new DynamoDB(amazonDynamoDB);
        // Initialize tables will be called after @Value injection via @PostConstruct
    }

    @jakarta.annotation.PostConstruct
    private void initialize() {
        initializeTables();
    }

    private void initializeTables() {
        createSessionsTableIfNotExists();
        createRevocationsTableIfNotExists();
    }

    private void createSessionsTableIfNotExists() {
        try {
            amazonDynamoDB.describeTable(sessionsTableName);
            log.info("Sessions table already exists: {}", sessionsTableName);
        } catch (ResourceNotFoundException e) {
            log.info("Creating sessions table: {}", sessionsTableName);
            CreateTableRequest request = new CreateTableRequest()
                    .withTableName(sessionsTableName)
                    .withKeySchema(
                            new KeySchemaElement("sessionId", KeyType.HASH),
                            new KeySchemaElement("username", KeyType.RANGE)
                    )
                    .withAttributeDefinitions(
                            new AttributeDefinition("sessionId", ScalarAttributeType.S),
                            new AttributeDefinition("username", ScalarAttributeType.S)
                    )
                    .withProvisionedThroughput(new ProvisionedThroughput(5L, 5L));
            amazonDynamoDB.createTable(request);
            log.info("Sessions table created: {}", sessionsTableName);
        }
    }

    private void createRevocationsTableIfNotExists() {
        try {
            amazonDynamoDB.describeTable(revocationsTableName);
            log.info("Revocations table already exists: {}", revocationsTableName);
        } catch (ResourceNotFoundException e) {
            log.info("Creating revocations table: {}", revocationsTableName);
            CreateTableRequest request = new CreateTableRequest()
                    .withTableName(revocationsTableName)
                    .withKeySchema(new KeySchemaElement("tokenId", KeyType.HASH))
                    .withAttributeDefinitions(
                            new AttributeDefinition("tokenId", ScalarAttributeType.S)
                    )
                    .withProvisionedThroughput(new ProvisionedThroughput(5L, 5L));
            amazonDynamoDB.createTable(request);
            log.info("Revocations table created: {}", revocationsTableName);
        }
    }

    public void createSession(String username, String accessToken, String refreshToken) {
        Table table = dynamoDB.getTable(sessionsTableName);
        String sessionId = UUID.randomUUID().toString();

        Item item = new Item()
                .withPrimaryKey("sessionId", sessionId, "username", username)
                .withString("accessToken", accessToken)
                .withString("refreshToken", refreshToken)
                .withLong("createdAt", Instant.now().getEpochSecond())
                .withLong("expiresAt", Instant.now().plusSeconds(86400).getEpochSecond());

        table.putItem(new PutItemSpec().withItem(item));
    }

    public void updateSession(String username, String newAccessToken, String refreshToken) {
        Table table = dynamoDB.getTable(sessionsTableName);
        
        // Find existing session by username and refreshToken
        // Note: This is a simplified implementation. In production, you'd want to query by GSI
        Item item = new Item()
                .withPrimaryKey("sessionId", UUID.randomUUID().toString(), "username", username)
                .withString("accessToken", newAccessToken)
                .withString("refreshToken", refreshToken)
                .withLong("createdAt", Instant.now().getEpochSecond())
                .withLong("expiresAt", Instant.now().plusSeconds(86400).getEpochSecond());

        table.putItem(new PutItemSpec().withItem(item));
    }

    public boolean isTokenRevoked(String token) {
        Table table = dynamoDB.getTable(revocationsTableName);
        String tokenId = generateTokenId(token);

        GetItemSpec spec = new GetItemSpec()
                .withPrimaryKey("tokenId", tokenId);

        Item item = table.getItem(spec);
        return item != null;
    }

    public void revokeToken(String token) {
        Table table = dynamoDB.getTable(revocationsTableName);
        String tokenId = generateTokenId(token);

        Item item = new Item()
                .withPrimaryKey("tokenId", tokenId)
                .withLong("revokedAt", Instant.now().getEpochSecond())
                .withString("token", token.substring(0, Math.min(50, token.length())));

        table.putItem(new PutItemSpec().withItem(item));
    }

    private String generateTokenId(String token) {
        return String.valueOf(token.hashCode());
    }
}

