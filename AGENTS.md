

\# ProcureFlow — Agent Instructions



\## 1. Project Overview



ProcureFlow is an AI-powered Procurement and Invoice Management Platform for small and medium-sized businesses.



It manages:

\- Vendor records

\- Purchase requests

\- Approval and rejection workflows

\- Purchase orders

\- Invoice uploads and processing

\- Invoice and purchase order discrepancy detection

\- Payment tracking

\- Spending dashboards and reports



The application should solve a realistic business problem and demonstrate production-oriented software engineering practices.



\## 2. Technology Stack



\### Backend

\- Java 25

\- Spring Boot

\- Spring MVC

\- Spring Data JPA

\- Hibernate

\- Spring Security

\- JWT authentication

\- PostgreSQL

\- Flyway

\- Maven

\- Swagger / OpenAPI

\- JUnit 5 and Mockito



\### Frontend

\- React

\- TypeScript

\- Tailwind CSS



\### AI

\- Google Gemini API for invoice data extraction.



\### DevOps and Deployment

\- Git and GitHub

\- Docker and Docker Compose

\- GitHub Actions

\- AWS (deployment stage)

\- Spring Boot Actuator



Verify compatible stable dependency versions before project initialization. Do not blindly upgrade dependencies.



\## 3. Architecture



Build a Modular Monolith.



Do not introduce microservices, Kafka, Kubernetes or Redis without an explicit requirement.



Backend should follow layered architecture:



Controller → Service → Repository → Database



Use DTOs for API requests and responses. Do not expose JPA entities directly through APIs.



Keep responsibilities separated and business logic inside service classes.



\## 4. User Roles



The application has three primary roles:



\- EMPLOYEE: Creates and tracks purchase requests.

\- MANAGER: Approves or rejects purchase requests.

\- FINANCE: Manages purchase orders, invoices and payments.

\- ADMIN: Manages users, roles and system-level operations.



Implement role-based authorization and ownership checks.



\## 5. Core Business Workflow



1\. Employee creates a purchase request.

2\. Manager approves or rejects it.

3\. Procurement creates a purchase order for an approved request.

4\. Finance uploads the vendor invoice.

5\. Gemini extracts structured invoice information.

6\. Backend compares invoice details against the purchase order.

7\. Finance reviews discrepancies and records payment status.

8\. Dashboard displays spending and workflow information.



AI must assist with extraction, not independently approve invoices or initiate payments.



\## 6. Development Rules



\- Understand requirements before implementing features.

\- Implement one feature at a time.

\- Do not generate the entire application in one go.

\- Explain important architectural decisions.

\- Prefer readable, maintainable Java code.

\- Follow standard Spring Boot conventions.

\- Validate API inputs.

\- Handle exceptions properly.

\- Use DTOs and appropriate HTTP status codes.

\- Write meaningful tests.

\- Never hardcode credentials, API keys or secrets.

\- Use environment variables for sensitive configuration.

\- Avoid unnecessary dependencies and overengineering.



\## 7. Collaboration Rules



The developer is learning backend development and must understand the generated code.



For each feature:



1\. Explain the requirement.

2\. Identify the files involved.

3\. Explain the implementation approach.

4\. Implement the feature.

5\. Explain important classes and methods.

6\. Run relevant tests.

7\. Report any remaining issues.



Do not overwrite existing working code unnecessarily.



Do not modify unrelated files.



Ask before making major architectural changes or introducing new technologies.



\## 8. Git Rules



\- Make small, meaningful commits.

\- Do not commit broken code.

\- Never push secrets or environment files.

\- Explain significant changes before committing.

\- Do not perform destructive Git operations without permission.



