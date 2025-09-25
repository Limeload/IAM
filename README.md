# Identity Access Manager (IAM) for Distributed Services

A secure, production-ready authentication and authorization service for microservices architecture built with Spring Boot, JWT, OAuth2, AWS Lambda, and DynamoDB.

## Features

- **JWT Authentication**: Secure token-based authentication with access and refresh tokens
- **Token Rotation**: Automatic token rotation based on expiration threshold
- **OAuth2 Support**: Full OAuth2 authorization server implementation
- **Permission Groups**: Role-based access control (RBAC) with permission groups
- **Audit Logging**: Comprehensive audit logging for all authentication and authorization events
- **AWS Lambda Integration**: Serverless token verification using AWS Lambda
- **DynamoDB Integration**: Session persistence and token revocation lists in DynamoDB
- **Multi-Environment CI/CD**: Automated deployments using GitLab CI/CD

## Tech Stack

- **Java 17**
- **Spring Boot 3.2.0**
- **Spring Security** with OAuth2
- **JWT** (JSON Web Tokens)
- **AWS Lambda** for token verification
- **DynamoDB** for session and revocation management
- **PostgreSQL** for user and permission data
- **Maven** for dependency management
- **GitLab CI/CD** for automated deployments

## Architecture

```
┌─────────────┐
│  Client     │
│  Services   │
└──────┬──────┘
       │
       │ JWT Token
       ▼
┌─────────────────────────────────┐
│   IAM Service (Spring Boot)     │
│   - Authentication              │
│   - Authorization               │
│   - Token Generation            │
│   - Token Rotation              │
└──────┬──────────────────────────┘
       │
       ├──────────────┬──────────────┐
       │              │              │
       ▼              ▼              ▼
┌──────────┐  ┌──────────┐  ┌──────────┐
│PostgreSQL│  │DynamoDB  │  │AWS Lambda│
│          │  │          │  │          │
│- Users   │  │- Sessions│  │- Token   │
│- Perms   │  │- Revoked │  │  Verify │
│- Groups  │  │- Audit   │  │          │
└──────────┘  └──────────┘  └──────────┘
```

## Prerequisites

- Java 17 or higher
- Maven 3.6+
- PostgreSQL 12+
- AWS Account (for Lambda and DynamoDB)
- GitLab account (for CI/CD)

## Setup

### 1. Database Setup

Create a PostgreSQL database:

```sql
CREATE DATABASE iam_db;
CREATE USER iam_user WITH PASSWORD 'iam_password';
GRANT ALL PRIVILEGES ON DATABASE iam_db TO iam_user;
```

### 2. Configuration

Copy and configure `application.yml`:

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/iam_db
    username: iam_user
    password: iam_password

jwt:
  secret: your-256-bit-secret-key-change-this-in-production
  expiration: 3600000  # 1 hour
  refresh-expiration: 86400000  # 24 hours
  rotation-threshold: 0.3  # Rotate when 30% of lifetime remains

aws:
  region: us-east-1
  dynamodb:
    table:
      sessions: iam_sessions
      revocations: iam_token_revocations
      audit-logs: iam_audit_logs
```

### 3. AWS Setup

#### Create DynamoDB Tables

```bash
# Sessions table
aws dynamodb create-table \
  --table-name iam_sessions \
  --attribute-definitions \
    AttributeName=sessionId,AttributeType=S \
    AttributeName=username,AttributeType=S \
  --key-schema \
    AttributeName=sessionId,KeyType=HASH \
    AttributeName=username,KeyType=RANGE \
  --provisioned-throughput ReadCapacityUnits=5,WriteCapacityUnits=5

# Revocations table
aws dynamodb create-table \
  --table-name iam_token_revocations \
  --attribute-definitions \
    AttributeName=tokenId,AttributeType=S \
  --key-schema \
    AttributeName=tokenId,KeyType=HASH \
  --provisioned-throughput ReadCapacityUnits=5,WriteCapacityUnits=5

# Audit logs table
aws dynamodb create-table \
  --table-name iam_audit_logs \
  --attribute-definitions \
    AttributeName=auditId,AttributeType=S \
  --key-schema \
    AttributeName=auditId,KeyType=HASH \
  --provisioned-throughput ReadCapacityUnits=5,WriteCapacityUnits=5
```

#### Deploy Lambda Function

```bash
# Package the application
mvn clean package

# Deploy using AWS SAM
sam deploy --template-file template.yaml --stack-name iam-token-verifier
```

### 4. Build and Run

```bash
# Build the project
mvn clean install

# Run the application
mvn spring-boot:run
```

The application will start on `http://localhost:8080`

## API Endpoints

### Authentication

#### Register User
```http
POST /api/auth/register
Content-Type: application/json

{
  "username": "john_doe",
  "email": "john@example.com",
  "password": "securePassword123"
}
```

#### Login
```http
POST /api/auth/login
Content-Type: application/json

{
  "username": "john_doe",
  "password": "securePassword123"
}
```

Response:
```json
{
  "accessToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "refreshToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9...",
  "tokenType": "Bearer",
  "expiresIn": 3600000
}
```

#### Refresh Token
```http
POST /api/auth/refresh
Content-Type: application/json

{
  "refreshToken": "eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9..."
}
```

#### Rotate Token
```http
POST /api/auth/rotate
Authorization: Bearer <access_token>
```

#### Logout
```http
POST /api/auth/logout
Authorization: Bearer <access_token>
```

### Permission Groups

#### Get All Permission Groups
```http
GET /api/permission-groups
Authorization: Bearer <access_token>
```

#### Assign Permission Group
```http
POST /api/permission-groups/{groupId}/assign/{userId}
Authorization: Bearer <access_token>
```

### Audit Logs

#### Get Audit Logs
```http
GET /api/audit-logs?userId=1&startDate=2025-01-01T00:00:00&endDate=2025-01-31T23:59:59
Authorization: Bearer <access_token>
```

Query Parameters:
- `userId` (optional): Filter by user ID
- `username` (optional): Filter by username
- `action` (optional): Filter by action type
- `startDate` (optional): Start date (ISO 8601)
- `endDate` (optional): End date (ISO 8601)

### Lambda Token Verification

```http
GET https://<lambda-api-gateway-url>/verify?token=<jwt_token>
```

or

```http
GET https://<lambda-api-gateway-url>/verify
Authorization: Bearer <jwt_token>
```

## Permission Groups

Permission groups allow you to organize permissions and assign them to users. Example:

```java
// Create a permission
Permission readUsers = Permission.builder()
    .name("users:read")
    .resource("users")
    .action("read")
    .build();

// Create a permission group
PermissionGroup adminGroup = PermissionGroup.builder()
    .name("ADMIN")
    .description("Administrator group")
    .permissions(Set.of(readUsers))
    .build();

// Assign to user
userService.assignPermissionGroup(userId, "ADMIN");
```

## Token Rotation

Tokens are automatically rotated when they reach the rotation threshold (default: 30% of lifetime remaining). This can be triggered manually via the `/api/auth/rotate` endpoint.

## CI/CD Pipeline

The GitLab CI/CD pipeline includes:

1. **Build**: Compile the application
2. **Test**: Run unit and integration tests
3. **Package**: Create JAR artifacts
4. **Deploy Dev**: Automatic deployment to development
5. **Deploy Staging**: Manual deployment to staging
6. **Deploy Prod**: Manual deployment to production (tags only)

### Required CI/CD Variables

- `AWS_ACCESS_KEY_ID`
- `AWS_SECRET_ACCESS_KEY`
- `AWS_REGION_DEV`, `AWS_REGION_STAGING`, `AWS_REGION_PROD`
- `JWT_SECRET_DEV`, `JWT_SECRET_STAGING`, `JWT_SECRET_PROD`
- `LAMBDA_ROLE_ARN_DEV`, `LAMBDA_ROLE_ARN_STAGING`, `LAMBDA_ROLE_ARN_PROD`

## Security Considerations

1. **JWT Secret**: Use a strong, randomly generated secret key (minimum 256 bits)
2. **HTTPS**: Always use HTTPS in production
3. **Token Expiration**: Configure appropriate token expiration times
4. **Revocation**: Tokens are stored in DynamoDB revocation list for immediate invalidation
5. **Audit Logging**: All authentication events are logged for security auditing
6. **Password Security**: Passwords are hashed using BCrypt

## Development

### Running Tests

```bash
mvn test
```

### Code Style

The project follows standard Java conventions. Use your IDE's auto-formatting feature.

## Contributing

1. Fork the repository
2. Create a feature branch (`git checkout -b feature/amazing-feature`)
3. Commit your changes (`git commit -m 'Add some amazing feature'`)
4. Push to the branch (`git push origin feature/amazing-feature`)
5. Open a Pull Request

## License

This project is open source and available under the [MIT License](LICENSE).

## Author

Developed as part of a distributed services architecture project.

## Acknowledgments

- Spring Security team for excellent security framework
- AWS for serverless infrastructure
- Open source community for various libraries and tools
