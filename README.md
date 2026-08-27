# E-commerce Computer Store - Backend

> WWW Course Project - Spring Boot REST API Service

This is the backend REST API service for the E-commerce Computer Store project, separated into its own repository.

## Repository Overview
- **Framework**: Spring Boot 4.1 / 3.x
- **Java Version**: Java 21
- **Database**: Microsoft SQL Server
- **Default Port**: `8080`
- **CORS Support**: Configured for `http://localhost:5173` (React Vite Frontend)

## Project Structure

```
ecommerce-computer-store-backend/
├── .mvn/                  # Maven Wrapper files
├── src/
│   ├── main/
│   │   ├── java/threads/tech/
│   │   │   ├── config/    # CORS & Application Configurations (CorsConfig.java)
│   │   │   ├── controller/# REST Controllers (DemoController.java, etc.)
│   │   │   └── EcommerceApplication.java
│   │   └── resources/     # application.properties
│   └── test/              # Unit & Integration Tests
├── mvnw / mvnw.cmd        # Maven Wrappers
├── pom.xml                # Dependencies & build configuration
└── README.md
```

## Running the Backend

### Prerequisites
- JDK 21 installed
- Microsoft SQL Server (for database integration)

### Launch Server

Using Maven Wrapper:
```bash
./mvnw spring-boot:run
```
*(On Windows CMD/PowerShell: `.\mvnw spring-boot:run`)*

The REST API will be accessible at: `http://localhost:8080`

### API Endpoints
- `GET /api/demo/password` - Demo authentication test endpoint

## CORS & Frontend Integration
CORS is explicitly configured in `src/main/java/threads/tech/config/CorsConfig.java` to allow requests originating from `http://localhost:5173` (Vite development server) with allowed methods `GET`, `POST`, `PUT`, `DELETE`, and `OPTIONS`.
