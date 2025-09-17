package com.iam.lambda;

import com.amazonaws.services.dynamodbv2.AmazonDynamoDB;
import com.amazonaws.services.dynamodbv2.AmazonDynamoDBClientBuilder;
import com.amazonaws.services.dynamodbv2.document.DynamoDB;
import com.amazonaws.services.dynamodbv2.document.Item;
import com.amazonaws.services.dynamodbv2.document.Table;
import com.amazonaws.services.dynamodbv2.document.spec.PutItemSpec;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.UUID;

@Slf4j
public class DynamoDBAuditLogger {

    private static final String AUDIT_LOGS_TABLE = System.getenv("AUDIT_LOGS_TABLE");
    private static final String AWS_REGION = System.getenv("AWS_REGION");
    
    private final DynamoDB dynamoDB;

    public DynamoDBAuditLogger() {
        AmazonDynamoDB client = AmazonDynamoDBClientBuilder.standard()
                .withRegion(AWS_REGION != null ? AWS_REGION : "us-east-1")
                .build();
        this.dynamoDB = new DynamoDB(client);
    }

    public void logAuditEvent(Long userId, String username, String action, String resource,
                             String status, String ipAddress, String userAgent, String details) {
        if (AUDIT_LOGS_TABLE == null) {
            log.warn("AUDIT_LOGS_TABLE not configured, skipping audit log");
            return;
        }

        try {
            Table table = dynamoDB.getTable(AUDIT_LOGS_TABLE);
            String auditId = UUID.randomUUID().toString();

            Item item = new Item()
                    .withPrimaryKey("auditId", auditId)
                    .withLong("userId", userId != null ? userId : 0L)
                    .withString("username", username != null ? username : "unknown")
                    .withString("action", action)
                    .withString("resource", resource != null ? resource : "")
                    .withString("status", status != null ? status : "UNKNOWN")
                    .withString("ipAddress", ipAddress != null ? ipAddress : "")
                    .withString("userAgent", userAgent != null ? userAgent : "")
                    .withString("details", details != null ? details : "")
                    .withLong("timestamp", Instant.now().getEpochSecond());

            table.putItem(new PutItemSpec().withItem(item));
        } catch (Exception e) {
            log.error("Failed to write audit log to DynamoDB", e);
        }
    }
}

