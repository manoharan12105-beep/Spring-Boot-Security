# Spring Security Complete Master Notes

> **Project:** `me.mano.springSecurity` | **Spring Boot:** 4.1.0 | **Java:** 21 | **JJWT:** 0.12.7 | **DB:** PostgreSQL
>
> *"After reading this document you will understand every class, every flow, every design decision — without needing any external reference."*

---

## Table of Contents

1. [Project Overview](#section-1---project-overview)
2. [Project Structure](#section-2---project-structure)
3. [Dependencies (pom.xml)](#section-3---dependencies)
4. [Users Entity](#section-4---users-entity)
5. [User Repository](#section-5---user-repository)
6. [Password Encoding](#section-6---password-encoding)
7. [SecurityConfig](#section-7---securityconfig)
8. [UserDetails Interface](#section-8---userdetails)
9. [UserPrincipal](#section-9---userprincipal)
10. [UserDetailsService](#section-10---userdetailsservice)
11. [AuthenticationManager](#section-11---authenticationmanager)
12. [Login Flow](#section-12---login-flow)
13. [JWT Theory](#section-13---jwt-theory)
14. [JwtService](#section-14---jwtservice)
15. [JwtFilter](#section-15---jwtfilter)
16. [SecurityContextHolder](#section-16---securitycontextholder)
17. [UsernamePasswordAuthenticationToken](#section-17---usernamepasswordauthenticationtoken)
18. [Complete Request Lifecycle](#section-18---complete-request-lifecycle)
19. [Common Errors](#section-19---common-errors)
20. [Debugging Guide](#section-20---debugging-guide)
21. [Interview Questions](#section-21---interview-questions)
22. [Future Enhancements](#section-22---future-enhancements)
23. [Spring Security Mental Model](#spring-security-mental-model)

---

# SECTION 1 — PROJECT OVERVIEW

## What This Project Does

This is a **Spring Boot REST API** that implements **stateless JWT-based authentication**. In plain English, this project:

1. Allows a **new user to register** (`POST /auth/register`) — stores the user in PostgreSQL with an encrypted password.
2. Allows a **registered user to log in** (`POST /auth/login`) — validates credentials and returns a **JWT token**.
3. **Protects every other endpoint** — any request to `/hello` (or any future endpoint) must carry a valid JWT token in the `Authorization` header.

If you hit `/hello` without a token, Spring Security will respond with **`401 Unauthorized`**.  
If you provide a valid JWT, Spring Security lets the request reach the controller.

---

## Why Spring Security is Needed

Imagine you have a bank API. Without security, anyone can:
- Read any user's account
- Transfer money without being logged in
- Delete other users

Spring Security is a **powerful, battle-tested framework** that sits in front of your application and enforces rules about who can do what. It handles:

| Problem | Spring Security Solution |
|---|---|
| Who are you? (Authentication) | Login endpoint + JWT validation |
| What can you do? (Authorization) | `authorizeHttpRequests()` rules |
| Password storage safety | BCryptPasswordEncoder |
| Session/token lifecycle | JWT with expiration |
| CSRF protection | Configurable (disabled for stateless APIs) |

---

## Authentication vs. Authorization

These two words are used constantly. Understand them deeply.

### Authentication — "WHO are you?"

Authentication is the process of **proving your identity**. It answers the question: *"Are you really who you claim to be?"*

**Real-world analogy:**  
You walk into a bank. The guard asks for your ID card. You show it. He verifies the photo matches your face. That is authentication.

In this project:
- You send `{"username": "mano", "password": "secret"}` to `/auth/login`
- The server checks the username exists in the database
- It compares your password against the encrypted hash in the database
- If they match → you are **authenticated**

### Authorization — "WHAT can you do?"

Authorization happens **after** authentication. It answers: *"Now that I know who you are, what are you allowed to do?"*

**Real-world analogy:**  
The bank guard verified your identity. But you are a regular customer, not an employee. You can access your account but NOT the vault.

In this project (currently simple):
- **`/auth/register`** — Anyone can access (public)
- **`/auth/login`** — Anyone can access (public)
- **`/hello`** — Only authenticated users can access

Future enhancement: ADMIN role can delete users, USER role cannot.

---

## Session Authentication vs. JWT Authentication

### Traditional Session-Based Authentication

```
CLIENT                          SERVER
  |                               |
  |-- POST /login (credentials) ->|
  |                               |-- Validates credentials
  |                               |-- Creates Session in MEMORY
  |                               |   (sessionId: "abc123" → userId: 5)
  |<-- 200 OK (Set-Cookie: JSESSIONID=abc123) --|
  |                               |
  |-- GET /profile                |
  |   Cookie: JSESSIONID=abc123 ->|
  |                               |-- Looks up session store
  |                               |-- Finds userId 5
  |<-- 200 OK (profile data) -----|
```

**Problems with sessions:**
- Server must **store session data in memory** — doesn't scale horizontally
- If you have 3 servers, session created on Server A is unknown to Server B
- Requires **sticky sessions** or **shared session store** (Redis)
- **Stateful** — server must remember you

### JWT Authentication (Used in This Project)

```
CLIENT                          SERVER
  |                               |
  |-- POST /login (credentials) ->|
  |                               |-- Validates credentials
  |                               |-- Creates JWT token (self-contained)
  |                               |   NO session stored on server
  |<-- 200 OK (token: "eyJ...") --|
  |                               |
  |-- GET /profile                |
  |   Authorization: Bearer eyJ->|
  |                               |-- Reads the JWT
  |                               |-- Verifies signature (no DB lookup needed)
  |                               |-- Extracts username from token
  |<-- 200 OK (profile data) -----|
```

**Advantages of JWT:**
- Server stores **NOTHING** — completely stateless
- Scales horizontally — any server can validate any token (they all share the secret key)
- Token is **self-contained** — it carries the user identity inside itself
- Works perfectly for **microservices** and **REST APIs**

---

## Why This Project Uses JWT

This project uses `SessionCreationPolicy.STATELESS` — meaning Spring Security is explicitly told **never create or use HTTP sessions**. JWT is the perfect fit because:

1. REST APIs are inherently stateless
2. Mobile apps, frontend SPAs, and microservices all work better with tokens
3. No server-side session management overhead
4. Tokens can be verified by any server instance

---

# SECTION 2 — PROJECT STRUCTURE

## Full Package Map

```
me.mano.springSecurity/
│
├── SpringSecurityApplication.java       ← Entry point
│
├── config/
│   └── SecurityConfig.java             ← Spring Security rules
│
├── controller/
│   ├── authController.java             ← /auth/register, /auth/login
│   └── UserController.java             ← /hello (protected endpoint)
│
├── dto/
│   └── LoginRequestDto.java            ← Login request shape
│
├── entity/
│   └── Users.java                      ← Database table mapping
│
├── repo/
│   └── UserRepo.java                   ← Database operations
│
├── security/
│   ├── JwtFilter.java                  ← Intercepts every request
│   ├── JwtService.java                 ← JWT create/validate/parse
│   ├── MyUserDetailsService.java       ← Loads user from DB for Spring
│   └── UserPrincipal.java              ← Wraps Users entity for Spring Security
│
└── service/
    └── UserService.java                ← Business logic (register, login)
```

---

## Architecture Diagram

```
┌─────────────────────────────────────────────────────────────┐
│                     INCOMING HTTP REQUEST                   │
└───────────────────────────┬─────────────────────────────────┘
                            │
                            ▼
┌─────────────────────────────────────────────────────────────┐
│              SPRING SECURITY FILTER CHAIN                   │
│                                                             │
│   ┌─────────────────────────────────────────────────────┐  │
│   │  JwtFilter (runs BEFORE UsernamePasswordFilter)     │  │
│   │   1. Read Authorization header                      │  │
│   │   2. Extract & validate JWT                         │  │
│   │   3. Set Authentication in SecurityContextHolder    │  │
│   └─────────────────────────────────────────────────────┘  │
│                           │                                 │
│   ┌─────────────────────────────────────────────────────┐  │
│   │  UsernamePasswordAuthenticationFilter (skipped)     │  │
│   └─────────────────────────────────────────────────────┘  │
│                           │                                 │
│   ┌─────────────────────────────────────────────────────┐  │
│   │  AuthorizationFilter                                │  │
│   │   - Is request to /auth/**? → permitAll             │  │
│   │   - Is SecurityContext populated? → allow           │  │
│   │   - Not authenticated? → 401                        │  │
│   └─────────────────────────────────────────────────────┘  │
└───────────────────────────┬─────────────────────────────────┘
                            │
                            ▼
┌─────────────────────────────────────────────────────────────┐
│                  DISPATCHER SERVLET                          │
│              (Routes to correct Controller)                  │
└───────────────────────────┬─────────────────────────────────┘
                            │
              ┌─────────────┴─────────────┐
              │                           │
              ▼                           ▼
  ┌─────────────────────┐    ┌─────────────────────┐
  │   authController    │    │   UserController     │
  │  /auth/register     │    │  /hello (protected)  │
  │  /auth/login        │    └─────────────────────┘
  └─────────────────────┘
              │
              ▼
  ┌─────────────────────┐
  │    UserService      │
  │  register()         │
  │  verify()           │
  └─────────────────────┘
              │
      ┌───────┴────────┐
      │                │
      ▼                ▼
  ┌───────┐      ┌───────────┐
  │UserRepo│     │JwtService │
  │(DB ops)│     │(JWT ops)  │
  └───────┘      └───────────┘
```

---

## Package Responsibilities

| Package | Responsibility | Depends On |
|---|---|---|
| `config` | Security rules, beans | `security` package |
| `controller` | HTTP endpoints, request/response | `service`, `dto`, `entity` |
| `dto` | Data Transfer Objects (request shapes) | Nothing |
| `entity` | JPA database table mappings | Nothing |
| `repo` | Database queries | `entity` |
| `security` | JWT logic, UserDetails impl, Filter | `entity`, `repo` |
| `service` | Business logic | `repo`, `security`, `dto`, `entity` |

---

# SECTION 3 — DEPENDENCIES

## `pom.xml` Complete Analysis

### Parent POM — `spring-boot-starter-parent:4.1.0`

```xml
<parent>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-parent</artifactId>
    <version>4.1.0</version>
</parent>
```

**Why it exists:** This is not a regular dependency — it's a **parent project** that manages versions of ALL other Spring Boot starters. Without this, you'd have to specify exact versions for every single dependency. With this parent, Spring Boot ensures all libraries are compatible with each other.

**What it gives you automatically:**
- Default Java version (overridden to 21 in `<properties>`)
- Dependency management (no versions needed for most starters)
- Maven plugin configuration
- Resource filtering

---

### `spring-boot-starter-security`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security</artifactId>
</dependency>
```

**Purpose:** The entire Spring Security framework.

**What it brings:**
- `SecurityFilterChain` infrastructure
- `AuthenticationManager` and all authentication providers
- `UserDetailsService` interface and implementations
- `PasswordEncoder` hierarchy
- `SecurityContextHolder` and `SecurityContext`
- `OncePerRequestFilter` base class
- Default login page (which we disable)
- CSRF protection (which we disable for stateless APIs)

**Classes from this project that use it:**
- `SecurityConfig` (literally configures it)
- `JwtFilter` (extends `OncePerRequestFilter`)
- `UserPrincipal` (implements `UserDetails`)
- `MyUserDetailsService` (implements `UserDetailsService`)
- `UserService` (uses `AuthenticationManager`)

**Auto-protection behavior:** When this dependency is on the classpath, Spring Boot automatically secures ALL endpoints with HTTP Basic authentication. Our `SecurityConfig` overrides this default behavior with our custom JWT rules.

---

### `spring-boot-starter-webmvc`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-webmvc</artifactId>
</dependency>
```

**Purpose:** Enables Spring MVC — the framework for building REST controllers.

**What it brings:**
- `DispatcherServlet` — the front controller that routes HTTP requests
- `@RestController`, `@GetMapping`, `@PostMapping` support
- Jackson for JSON serialization/deserialization
- Embedded Tomcat server

**Classes using it:**
- `authController` — `@RestController`, `@PostMapping`, `@RequestBody`
- `UserController` — `@RestController`, `@GetMapping`

---

### `spring-boot-starter-data-jpa`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-data-jpa</artifactId>
</dependency>
```

**Purpose:** Object-Relational Mapping (ORM) — maps Java classes to database tables.

**What it brings:**
- Hibernate (JPA implementation)
- `JpaRepository` interface with built-in CRUD
- Transaction management (`@Transactional`)
- Entity management (`@Entity`, `@Id`, `@GeneratedValue`)

**Classes using it:**
- `Users.java` — `@Entity`, `@Id`, `@GeneratedValue`
- `UserRepo.java` — `extends JpaRepository<Users, Long>`

---

### `spring-boot-starter-validation`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-validation</artifactId>
</dependency>
```

**Purpose:** Bean Validation — validates object fields before processing.

**What it brings:**
- Jakarta Bean Validation API
- Hibernate Validator implementation
- `@NotBlank`, `@Email`, `@NotNull`, `@Size`, etc.

**Classes using it:**
- `Users.java` — `@NotBlank` on `username` and `password`, `@Email` on `email`

---

### `jjwt-api`, `jjwt-impl`, `jjwt-jackson`

```xml
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-api</artifactId>
    <version>0.12.7</version>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-impl</artifactId>
    <version>0.12.7</version>
    <scope>runtime</scope>
</dependency>
<dependency>
    <groupId>io.jsonwebtoken</groupId>
    <artifactId>jjwt-jackson</artifactId>
    <version>0.12.7</version>
    <scope>runtime</scope>
</dependency>
```

**Why three JARs?** JJWT uses a **split architecture**:

| JAR | Scope | Purpose |
|---|---|---|
| `jjwt-api` | Compile | Interfaces you code against (`Jwts`, `Claims`, etc.) |
| `jjwt-impl` | Runtime | Actual implementation of those interfaces |
| `jjwt-jackson` | Runtime | JSON parsing of JWT claims using Jackson |

**`runtime` scope means:** Your code never directly imports `jjwt-impl` or `jjwt-jackson` classes — they are plugged in automatically at runtime via Java's Service Provider Interface (SPI).

**Classes using it:**
- `JwtService.java` — ALL JWT operations (`Jwts.builder()`, `Jwts.parser()`, `Keys.hmacShaKeyFor()`)

---

### `postgresql`

```xml
<dependency>
    <groupId>org.postgresql</groupId>
    <artifactId>postgresql</artifactId>
    <scope>runtime</scope>
</dependency>
```

**Purpose:** JDBC driver for PostgreSQL.

**Why `runtime` scope?** Your Java code never directly imports PostgreSQL classes. Spring's DataSource configuration picks up the driver automatically at runtime using `spring.datasource.driver-class-name=org.postgresql.Driver`.

---

### `lombok`

```xml
<dependency>
    <groupId>org.projectlombok</groupId>
    <artifactId>lombok</artifactId>
    <optional>true</optional>
</dependency>
```

**Purpose:** Annotation processor that generates boilerplate Java code at **compile time**.

**`@Data` generates:**
- `getters` for all fields
- `setters` for all fields
- `toString()`
- `equals()` and `hashCode()`
- A required-args constructor

**Why `optional`?** Lombok is only needed at compile time. It should NOT be included in the final JAR (hence also excluded in `spring-boot-maven-plugin` configuration).

**Classes using it:**
- `Users.java` — `@Data`
- `LoginRequestDto.java` — `@Data`

---

### `spring-boot-starter-actuator`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-actuator</artifactId>
</dependency>
```

**Purpose:** Production-ready monitoring endpoints.

**What it provides:**
- `/actuator/health` — is the app healthy?
- `/actuator/info` — app information
- `/actuator/metrics` — performance metrics

> **Note:** In production, actuator endpoints themselves should be secured or restricted.

---

### `spring-boot-devtools`

```xml
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-devtools</artifactId>
    <scope>runtime</scope>
    <optional>true</optional>
</dependency>
```

**Purpose:** Developer convenience — automatically restarts the application when class files change, without needing to manually stop/start.

---

# SECTION 4 — USERS ENTITY

## The Full Class

```java
package me.mano.springSecurity.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Entity
@Data
public class Users {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank
    private String username;

    @Email
    private String email;

    @NotBlank
    private String password;
}
```

---

## Annotation-by-Annotation Deep Dive

### `@Entity`

**What it does:** Tells JPA (Hibernate) that this Java class **represents a database table**. Hibernate will:
1. At startup, look at this class
2. Check if a table named `users` exists in PostgreSQL
3. Because `spring.jpa.hibernate.ddl-auto=update`, it will create or update the table to match the fields

**Why class name is `Users` not `User`?** Spring/Hibernate uses the class name as the table name (lowercase). `users` is a plural, which is a common database convention.

**Without this annotation:** Hibernate ignores the class completely — no table, no SQL, nothing.

---

### `@Id`

**What it does:** Marks this field as the **Primary Key** of the table. Every row must have a unique, non-null `id`.

**Why Long?** `Long` (64-bit integer) supports up to 9.2 quintillion unique IDs. Using `int` (32-bit) would support only ~2 billion, which can be exhausted for popular apps.

---

### `@GeneratedValue(strategy = GenerationType.IDENTITY)`

**What it does:** Tells Hibernate **not to set the ID manually** — let the database generate it automatically.

`GenerationType.IDENTITY` uses the database's **auto-increment** (PostgreSQL: `SERIAL` or `BIGSERIAL`).

Other strategies:
- `SEQUENCE` — uses database sequences (more efficient for batch inserts)
- `TABLE` — uses a separate ID table (portable but slow)
- `AUTO` — Hibernate decides based on the database

**Why IDENTITY here?** PostgreSQL's auto-increment is simple, reliable, and works without extra configuration.

---

### `@NotBlank`

**What it does:** A **Bean Validation** constraint that checks:
- Value is NOT `null`
- Value is NOT an empty string `""`
- Value is NOT a whitespace-only string `"   "`

**When is it checked?** When you add `@Valid` or `@Validated` to the controller method parameter. Note: the current controller does NOT use `@Valid` — this is a potential improvement.

**Why on `username` and `password`?** A user with an empty username or password is meaningless and a security risk.

---

### `@Email`

**What it does:** Validates that the string matches a valid email address format (contains `@`, valid domain, etc.).

**Note:** `@Email` alone does NOT check if the email is `@NotNull`. A `null` email would pass `@Email` validation. For full protection, combine: `@Email @NotBlank`.

---

### `@Data` (Lombok)

**What it generates at compile time (you can see it in target/classes):**

```java
// Generated by Lombok - you don't write these:
public Long getId() { return id; }
public String getUsername() { return username; }
public String getEmail() { return email; }
public String getPassword() { return password; }
public void setId(Long id) { this.id = id; }
public void setUsername(String username) { this.username = username; }
// ... setters for all fields
// ... toString(), equals(), hashCode()
```

This is why `UserPrincipal` can call `user.getUsername()` and `user.getPassword()` even though you didn't write those methods.

---

## Resulting SQL Table Structure

```sql
CREATE TABLE users (
    id       BIGSERIAL PRIMARY KEY,    -- auto-generated Long, never null
    username VARCHAR(255) NOT NULL,    -- @NotBlank ensures not empty
    email    VARCHAR(255),             -- @Email validates format
    password VARCHAR(255) NOT NULL     -- stored as BCrypt hash
);
```

> **Critical Security Note:** The `password` column stores **BCrypt hashes**, NEVER the plain text password. Even if your database is hacked, the attacker cannot reverse the hashes back to passwords (more on this in Section 6).

---

# SECTION 5 — USER REPOSITORY

## The Full Class

```java
package me.mano.springSecurity.repo;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import me.mano.springSecurity.entity.Users;

@Repository
public interface UserRepo extends JpaRepository<Users, Long> {
    Users findByUsername(String username);
}
```

---

## `JpaRepository<Users, Long>` — Deep Explanation

`JpaRepository` is a **generic interface** with two type parameters:

| Type Parameter | Value | Meaning |
|---|---|---|
| `T` | `Users` | The entity class this repository manages |
| `ID` | `Long` | The type of the primary key field |

### Built-in Methods (you get for FREE by extending JpaRepository)

| Method | SQL Equivalent | Use Case |
|---|---|---|
| `save(user)` | `INSERT` or `UPDATE` | Register new user or update existing |
| `findById(1L)` | `SELECT * WHERE id=1` | Find by primary key |
| `findAll()` | `SELECT *` | Get all users |
| `deleteById(1L)` | `DELETE WHERE id=1` | Delete user |
| `count()` | `SELECT COUNT(*)` | Count users |
| `existsById(1L)` | `SELECT COUNT(*) > 0` | Check if user exists |

You **wrote zero lines of SQL** to get all of these.

---

## Custom Method: `findByUsername(String username)`

```java
Users findByUsername(String username);
```

**How does Spring create the implementation?**

Spring Data JPA parses the method name using **method name derivation** (also called query derivation):

```
findBy    Username
  │           │
  │           └── Field name in Users entity → generates WHERE username = ?
  └── SELECT *
```

**Generated SQL:**
```sql
SELECT * FROM users WHERE username = 'mano';
```

**You wrote one line. Spring wrote all the SQL. This is the magic of Spring Data JPA.**

### Method Derivation Vocabulary

| Keyword | Example | SQL |
|---|---|---|
| `findBy` | `findByUsername` | `WHERE username = ?` |
| `findByAnd` | `findByUsernameAndEmail` | `WHERE username = ? AND email = ?` |
| `findByOr` | `findByUsernameOrEmail` | `WHERE username = ? OR email = ?` |
| `findByContaining` | `findByUsernameContaining` | `WHERE username LIKE '%?%'` |
| `countBy` | `countByEmail` | `SELECT COUNT(*) WHERE email = ?` |
| `existsBy` | `existsByUsername` | `SELECT COUNT(*) > 0 WHERE username = ?` |

---

## `@Repository`

**What it does:** Marks this interface as a Spring-managed component (a bean). Spring will:
1. Find it during component scan
2. Create a runtime proxy class that implements all the methods
3. Register it in the Spring IoC container

**Important:** Even without `@Repository`, `JpaRepository` subinterfaces are auto-detected. But `@Repository` adds **exception translation** — JDBC-specific exceptions are wrapped into Spring's `DataAccessException` hierarchy, making error handling consistent.

---

# SECTION 6 — PASSWORD ENCODING

## Why Passwords Cannot Be Stored As Plain Text

**Scenario:** Your database is breached. An attacker has full access.

| Storage Method | What Attacker Gets | Damage |
|---|---|---|
| Plain text `"password123"` | Everyone's actual password | Complete access to all accounts, and all other sites where users reused the password |
| MD5/SHA hash | Hash value | Can be reversed using rainbow tables in seconds |
| BCrypt hash | `$2a$10$...` | Computationally infeasible to reverse (would take years per password) |

BCrypt is the industry standard. **Always use it.**

---

## BCryptPasswordEncoder — Deep Explanation

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(10);
}
```

### What BCrypt Does

BCrypt is a **one-way hashing algorithm** with built-in salting.

**Step 1 — Add a salt:**
A **salt** is a random string added to the password before hashing. It ensures two users with the same password get different hashes.

```
user1: "password123" + "XY7K....(random salt)" → hash1
user2: "password123" + "AB3Z....(random salt)" → hash2
// hash1 ≠ hash2 even though passwords are identical!
```

**Why salting matters:** Without salting, an attacker can precompute a dictionary of hashes (called a **rainbow table**). With salting, they'd need a separate table per salt — computationally impossible.

**Step 2 — Hash repeatedly (work factor):**
The `10` in `BCryptPasswordEncoder(10)` is the **strength/work factor**. BCrypt performs `2^10 = 1024` rounds of hashing.

| Strength | Hashing Time | Security |
|---|---|---|
| 4 | ~1ms | Too fast — attacker can try billions/second |
| 10 | ~100ms | Good balance (default) |
| 12 | ~300ms | High security — slightly slower login |
| 14 | ~1000ms | Very high — noticeable delay |

**The trick:** Increasing strength exponentially increases attacker's time but only linearly increases your users' wait time.

---

## `encode()` Method

```java
// In UserService.register():
user.setPassword(passwordEncoder.encode(user.getPassword()));
```

**What happens:**
1. Takes plain text `"myPassword123"`
2. Generates a cryptographically random 16-byte salt
3. Runs BCrypt 1024 times (strength 10)
4. Encodes salt + hash into a single string: `$2a$10$XY7K....(60 chars total)`
5. This 60-character string is stored in the database

**Every call to `encode("myPassword123")` produces a DIFFERENT result** because a new salt is generated each time. This is by design.

---

## `matches()` Method

```java
// Used internally by AuthenticationManager during login:
passwordEncoder.matches("myPassword123", "$2a$10$XY7K...storedHash");
```

**What happens:**
1. Takes the plain text from the login request
2. Extracts the salt from the stored hash (the salt is embedded in the hash string)
3. Re-hashes the plain text WITH THE SAME SALT
4. Compares the result to the stored hash
5. Returns `true` if they match, `false` otherwise

**Why we never call `decode()`:** BCrypt is **mathematically one-way**. There is no decryption. You can only verify by re-hashing with the same salt.

---

## Interview Questions on Password Encoding

**Q: Can you reverse a BCrypt hash?**  
A: No. BCrypt is designed to be computationally irreversible. You can only verify by re-hashing.

**Q: Why does `encode("password")` return a different value each time?**  
A: Because a new random salt is generated each time.

**Q: What if two users have the same password?**  
A: Their hashes will be different because different salts are used.

**Q: What does the `$2a$10$` prefix mean in a BCrypt hash?**  
A: `$2a$` is the BCrypt version identifier. `$10$` is the work factor (strength).

---

# SECTION 7 — SECURITYCONFIG

## The Full Class

```java
package me.mano.springSecurity.config;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

    @Autowired
    private JwtFilter jwtFilter;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {

        http.csrf(csrf -> csrf.disable());

        http.sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));

        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/auth/register", "/auth/login")
                .permitAll()
                .anyRequest()
                .authenticated());

        http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(10);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
        return config.getAuthenticationManager();
    }
}
```

---

## Line-by-Line Explanation

### `@Configuration`

**What it does:** Tells Spring that this class contains **bean definitions**. Spring processes all `@Bean` methods inside this class and registers their return values in the ApplicationContext.

**Without it:** Spring wouldn't find the `SecurityFilterChain`, `PasswordEncoder`, or `AuthenticationManager` beans.

---

### `@EnableWebSecurity`

**What it does:** Enables Spring Security's web security support.

**Technically:** It imports `WebSecurityConfiguration` and `HttpSecurityConfiguration`, which set up the entire security infrastructure.

**Without it in Spring Boot:** Spring Boot's auto-configuration (`SecurityAutoConfiguration`) would still apply basic security. `@EnableWebSecurity` gives you **full control** to override everything.

---

### `@Autowired private JwtFilter jwtFilter`

Spring injects the `JwtFilter` bean (marked with `@Component`) here. This is then added to the filter chain in `http.addFilterBefore(...)`.

---

### `http.csrf(csrf -> csrf.disable())`

**What CSRF is:**  
Cross-Site Request Forgery is an attack where a malicious website tricks your browser into making authenticated requests to another website (where you're logged in via cookie).

**Example attack:**
1. You log in to `bank.com` — browser stores session cookie
2. You visit `evil.com`
3. `evil.com` has a hidden form that submits to `bank.com/transfer?amount=1000`
4. Your browser automatically sends the session cookie
5. Bank processes the transfer because cookie is valid!

**CSRF protection:** Spring Security generates a secret CSRF token and requires it with every state-changing request. If it's missing → reject.

**Why we disable it for this project:**  
JWT-based stateless APIs don't use cookies for authentication. Without cookies, CSRF attacks can't happen (the attacker can't steal your JWT from another domain). Disabling CSRF is **safe and correct** for stateless JWT APIs.

---

### `http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))`

**What it does:** Instructs Spring Security to **never create or use HTTP sessions**.

**Without this:** Spring Security would still try to save `SecurityContext` in an HTTP session after authentication, and retrieve it in subsequent requests. This is the traditional session-based approach.

**With `STATELESS`:** No sessions created. No session data stored anywhere on the server. Every request must carry its own authentication (JWT token).

**`SessionCreationPolicy` options:**

| Policy | Behavior |
|---|---|
| `ALWAYS` | Always create a session |
| `IF_REQUIRED` | Create session only if needed (default) |
| `NEVER` | Never create, but use if exists |
| `STATELESS` | Never create, never use (our choice) |

---

### `http.authorizeHttpRequests(...)`

This is where **authorization rules** are defined. It reads like English:

```java
http.authorizeHttpRequests(auth -> auth
    .requestMatchers("/auth/register", "/auth/login")  // For these paths...
    .permitAll()                                        // ...allow anyone
    .anyRequest()                                       // For everything else...
    .authenticated());                                  // ...must be authenticated
```

**Order matters!** Rules are evaluated **top to bottom, first match wins**. If you put `.anyRequest().authenticated()` first, even `/auth/login` would require authentication — a catch-22!

**`permitAll()` vs `authenticated()` vs `hasRole("ADMIN")`:**

| Method | Meaning |
|---|---|
| `permitAll()` | Anyone (logged in or not) can access |
| `anonymous()` | Only unauthenticated users |
| `authenticated()` | Must be authenticated (any role) |
| `hasRole("ADMIN")` | Must be authenticated AND have ADMIN role |
| `hasAnyRole("ADMIN","USER")` | Must have one of the specified roles |
| `hasAuthority("READ_PRIVILEGES")` | Must have the exact authority string |

---

### `http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)`

**What it does:** Inserts our `JwtFilter` into the filter chain, **before** Spring's built-in `UsernamePasswordAuthenticationFilter`.

**Why before?** We need to populate the `SecurityContext` (prove who the user is) BEFORE Spring Security checks if the request is authorized. If we add it after, the security check would fail first.

**The filter chain order (simplified):**

```
Request
   │
   ▼
[JwtFilter]                    ← We add our filter HERE
   │
   ▼
[UsernamePasswordAuthFilter]   ← Spring's built-in (handles form login)
   │
   ▼
[ExceptionTranslationFilter]   ← Converts security exceptions to HTTP responses
   │
   ▼
[AuthorizationFilter]          ← Checks if current user can access this URL
   │
   ▼
Controller
```

---

### `return http.build()`

Finalizes the configuration and creates the `SecurityFilterChain` bean.

---

### PasswordEncoder Bean

```java
@Bean
public PasswordEncoder passwordEncoder() {
    return new BCryptPasswordEncoder(10);
}
```

**Why a `@Bean`?** Spring needs to inject this wherever `PasswordEncoder` is needed. `UserService` uses it to hash passwords during registration. `AuthenticationManager` uses it internally to verify passwords during login.

**Why not just `new BCryptPasswordEncoder(10)` everywhere?** Creating it as a bean ensures:
1. Only ONE instance exists (singleton by default)
2. Spring can inject it consistently everywhere
3. You can swap implementations (e.g., to Argon2) in one place

---

### AuthenticationManager Bean

```java
@Bean
public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
}
```

**Why do we need to expose this as a bean?**  
`AuthenticationManager` is configured internally by Spring Security. By default, you can't inject it via `@Autowired` in your service classes. By explicitly exposing it as a `@Bean`, we allow `UserService` to `@Autowired` it.

`AuthenticationConfiguration.getAuthenticationManager()` returns the fully configured `AuthenticationManager` that knows about your `UserDetailsService` and `PasswordEncoder`.

---

# SECTION 8 — USERDETAILS

## What Is UserDetails?

`UserDetails` is an **interface** defined by Spring Security. It is the contract that Spring Security expects for any "user" object it works with.

**The core problem it solves:**  
Spring Security doesn't know your `Users` entity. It doesn't know you have a `username` field or a `password` field. It could be any Java application with any user model. Spring Security needed a **universal contract** that every application implements.

`UserDetails` is that contract.

---

## Every Method Explained

```java
public interface UserDetails extends Serializable {

    // What roles/permissions does this user have?
    Collection<? extends GrantedAuthority> getAuthorities();

    // What is the user's encoded password?
    String getPassword();

    // What is the user's username (unique identifier)?
    String getUsername();

    // Has this account expired? (e.g., trial period ended)
    boolean isAccountNonExpired();

    // Is this account locked? (e.g., too many failed logins)
    boolean isAccountNonLocked();

    // Have the credentials (password) expired? (e.g., must reset every 90 days)
    boolean isCredentialsNonExpired();

    // Is this account enabled? (e.g., email not yet verified)
    boolean isEnabled();
}
```

### `getAuthorities()`

Returns a collection of `GrantedAuthority` objects — essentially role names like `ROLE_ADMIN`, `ROLE_USER`.

In this project: `Collections.emptyList()` — no roles yet (Section 22 covers adding roles).

### `getPassword()`

Returns the **BCrypt-hashed** password. Spring Security uses this to call `passwordEncoder.matches(rawPassword, hashedPassword)`.

### `getUsername()`

Returns the unique identifier. It doesn't have to be literally a "username" — it could be an email, user ID, etc. It's just the string that uniquely identifies the user.

### `isAccountNonExpired()`

**Use case:** Subscription-based apps where accounts expire after a trial period. If returns `false`, Spring Security rejects the authentication even with correct credentials.

### `isAccountNonLocked()`

**Use case:** After 5 failed login attempts, lock the account for 30 minutes. If returns `false`, Spring Security rejects even correct credentials.

### `isCredentialsNonExpired()`

**Use case:** Corporate applications that require password changes every 90 days. If returns `false`, user must change password even though their current one is correct.

### `isEnabled()`

**Use case:** Email verification — account is created but not enabled until email is confirmed. If returns `false`, Spring Security rejects authentication.

**In this project:** All four account status methods return `true` — the project doesn't implement these features yet (they're future enhancements).

---

## Why Doesn't Spring Security Use `Users` Entity Directly?

**Imagine if Spring Security used your entity directly:**
- Your `Users` entity must have EXACTLY the field names Spring expects
- You'd lose control over your entity design
- Every project would have to follow Spring's schema

**The UserDetails contract solves this:**
- YOUR entity (`Users`) has YOUR field names
- YOU write `UserPrincipal` that translates your fields to what Spring expects
- Spring Security works with `UserDetails` — it doesn't care about your entity

This is the **Adapter Pattern** in practice.

---

# SECTION 9 — USERPRINCIPAL

## The Full Class

```java
package me.mano.springSecurity.security;

public class UserPrincipal implements UserDetails {

    private Users user;  // ← Holds reference to your entity

    public UserPrincipal(Users user) {
        this.user = user;
    }

    @Override
    public boolean isAccountNonExpired() { return true; }

    @Override
    public boolean isAccountNonLocked() { return true; }

    @Override
    public boolean isCredentialsNonExpired() { return true; }

    @Override
    public boolean isEnabled() { return true; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return Collections.emptyList();  // No roles yet
    }

    @Override
    public String getPassword() {
        return user.getPassword();  // Delegates to entity
    }

    @Override
    public String getUsername() {
        return user.getUsername();  // Delegates to entity
    }
}
```

---

## Why UserPrincipal Wraps Users

`UserPrincipal` is an **Adapter** — it wraps your `Users` entity and adapts it to the `UserDetails` interface that Spring Security expects.

```
Spring Security                 Your Application
    │                                  │
    │  needs UserDetails               │  has Users entity
    │                                  │
    └──────────┐    ┌──────────────────┘
               │    │
               ▼    ▼
          ┌──────────────┐
          │ UserPrincipal │  ← Adapter
          │               │
          │ user → Users  │  ← Wraps your entity
          └──────────────┘
```

---

## Why `getAuthorities()` Returns Empty List

The project currently has no role-based access control. Every authenticated user has the same access level. The `emptyList()` means "no specific roles" but the user is still **authenticated**.

**Future enhancement (Section 22):**
```java
@Override
public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole()));
}
```

---

## What `Collections.emptyList()` Does

Returns an immutable empty list. Spring Security accepts this — it means the user has no specific roles/authorities beyond being authenticated.

---

# SECTION 10 — USERDETAILSSERVICE

## The Full Class

```java
package me.mano.springSecurity.security;

/**
 * This gets the data/entity from the Database and pass it to the UserDetails implement.
 */
@Service
public class MyUserDetailsService implements UserDetailsService {

    @Autowired
    private UserRepo userRepo;

    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        Users user = userRepo.findByUsername(username);

        if (user == null) {
            throw new UsernameNotFoundException("User not found");
        }

        return new UserPrincipal(user);
    }
}
```

---

## Why `UserDetailsService` Interface Exists

Spring Security's `AuthenticationManager` needs to load users from "somewhere" during authentication. It doesn't know if you're using a database, LDAP, in-memory list, or a remote API.

`UserDetailsService` is the **strategy interface** — you implement it to tell Spring Security WHERE and HOW to load your users.

```java
public interface UserDetailsService {
    UserDetails loadUserByUsername(String username) throws UsernameNotFoundException;
}
```

---

## `loadUserByUsername()` — Step by Step

```
AuthenticationManager calls:
    loadUserByUsername("mano")
            │
            ▼
    userRepo.findByUsername("mano")
            │
            ▼
    SQL: SELECT * FROM users WHERE username = 'mano'
            │
            ▼
    Returns Users entity (or null)
            │
            ▼
    if null → throw UsernameNotFoundException("User not found")
            │
            ▼
    return new UserPrincipal(user)
            │
            ▼
    AuthenticationManager now has UserDetails
    → compares passwords using PasswordEncoder
```

---

## `UsernameNotFoundException`

A specific exception from Spring Security. When `AuthenticationManager` catches this:
- It translates it to an `AuthenticationException`
- The client receives `401 Unauthorized`
- The actual exception message is NOT sent to the client (security best practice — don't reveal if a username exists)

---

## The Complete Flow

```
[UserService.verify()]
        │
        │ calls authenticationManager.authenticate(token)
        ▼
[AuthenticationManager]
        │
        │ calls loadUserByUsername(username)
        ▼
[MyUserDetailsService]
        │
        │ calls userRepo.findByUsername(username)
        ▼
[UserRepo → PostgreSQL]
        │
        │ returns Users entity
        ▼
[MyUserDetailsService]
        │
        │ wraps in UserPrincipal, returns UserDetails
        ▼
[AuthenticationManager]
        │
        │ calls passwordEncoder.matches(rawPassword, hashedPassword)
        ▼
[BCryptPasswordEncoder]
        │
        │ returns true or false
        ▼
[AuthenticationManager]
        │
        │ if true → returns authenticated Authentication object
        │ if false → throws BadCredentialsException
        ▼
[UserService.verify()]
        │
        │ if authenticated → generates JWT
        ▼
[JwtService.generateToken(username)]
        │
        ▼
[Client receives JWT token]
```

---

# SECTION 11 — AUTHENTICATIONMANAGER

## What Is AuthenticationManager?

`AuthenticationManager` is the **central authority** for authentication in Spring Security. It receives an authentication request, processes it, and returns a fully authenticated object (or throws an exception).

```java
public interface AuthenticationManager {
    Authentication authenticate(Authentication authentication) throws AuthenticationException;
}
```

---

## The Default Implementation: ProviderManager

When you call `config.getAuthenticationManager()`, Spring returns a `ProviderManager` instance. `ProviderManager` has a **list of `AuthenticationProvider`s**.

For username/password authentication (our case), it uses `DaoAuthenticationProvider`:

```
ProviderManager
    │
    └── DaoAuthenticationProvider
            │
            ├── UserDetailsService (→ MyUserDetailsService)
            └── PasswordEncoder   (→ BCryptPasswordEncoder)
```

---

## Internal `authenticate()` Flow

```java
// What YOU call in UserService:
Authentication auth = authenticationManager.authenticate(
    new UsernamePasswordAuthenticationToken("mano", "rawPassword")
);
```

**Inside `ProviderManager.authenticate()`:**
1. Receives `UsernamePasswordAuthenticationToken("mano", "rawPassword")`
2. Delegates to `DaoAuthenticationProvider`

**Inside `DaoAuthenticationProvider.authenticate()`:**
1. Calls `myUserDetailsService.loadUserByUsername("mano")`
2. Gets back `UserPrincipal` (with BCrypt hash)
3. Calls `passwordEncoder.matches("rawPassword", "$2a$10$...")`
4. If `true`: creates new `UsernamePasswordAuthenticationToken("mano", null, emptyList())` — **this time with authorities, marking it as authenticated**
5. If `false`: throws `BadCredentialsException`

---

## Why We Create the `AuthenticationManager` Bean

```java
@Bean
public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
}
```

By default, `AuthenticationManager` is created internally by Spring Security and is NOT exposed as a bean. If you try to `@Autowired AuthenticationManager` in `UserService` without this bean definition, Spring throws `NoSuchBeanDefinitionException`.

This line "exports" the internal `AuthenticationManager` into the Spring IoC container where it can be injected.

---

# SECTION 12 — LOGIN FLOW

## LoginRequestDto

```java
@Data
public class LoginRequestDto {
    private String username;
    private String password;
}
```

**Why a DTO instead of using the `Users` entity directly?**

| Reason | Explanation |
|---|---|
| **Security** | `Users` entity has an `id` and `email` — you don't want those in the login request |
| **Validation** | Login needs different validation rules than registration |
| **Decoupling** | If you change the entity schema, the login API contract doesn't break |
| **Clarity** | Explicitly says: this object is ONLY for login requests |
| **Flexibility** | Could add `rememberMe`, `deviceId`, `captchaToken` fields without polluting entity |

---

## The Login Endpoint

```java
@PostMapping("/login")
public String login(@RequestBody LoginRequestDto loginRequest) {
    return userService.verify(loginRequest);
}
```

**`@RequestBody`:** Spring reads the JSON body of the HTTP request and deserializes it into a `LoginRequestDto` object using Jackson.

---

## `UserService.verify()` — Complete Login Logic

```java
public String verify(LoginRequestDto loginRequest) {
    Authentication authentication = authenticationManager.authenticate(
        new UsernamePasswordAuthenticationToken(
            loginRequest.getUsername(),
            loginRequest.getPassword()
        )
    );

    if (authentication.isAuthenticated()) {
        return jwtService.generateToken(loginRequest.getUsername());
    }

    return "Not Authenticated";
}
```

**Step 1:** Create an **unauthenticated** `UsernamePasswordAuthenticationToken` with username and raw password.  
**Step 2:** Pass it to `authenticationManager.authenticate()` — this is where the real work happens.  
**Step 3:** If authentication succeeds, generate and return a JWT token.  
**Step 4:** The client stores this token and uses it for all future requests.

---

## Complete Login Lifecycle

```
CLIENT                              SERVER
  │                                   │
  │  POST /auth/login                 │
  │  Body: {                          │
  │    "username": "mano",            │
  │    "password": "secret123"        │
  │  }                                │
  │ ─────────────────────────────────>│
  │                                   │
  │                           [JwtFilter runs]
  │                           └→ No "Authorization" header
  │                           └→ filterChain.doFilter() (passes through)
  │                                   │
  │                           [AuthorizationFilter]
  │                           └→ /auth/login matches permitAll()
  │                           └→ Request allowed through
  │                                   │
  │                           [authController.login()]
  │                           └→ calls userService.verify(dto)
  │                                   │
  │                           [UserService.verify()]
  │                           └→ authenticationManager.authenticate(
  │                                  new UPAT("mano", "secret123"))
  │                                   │
  │                           [DaoAuthenticationProvider]
  │                           └→ loadUserByUsername("mano")
  │                                   │
  │                           [MyUserDetailsService]
  │                           └→ userRepo.findByUsername("mano")
  │                                   │
  │                           [PostgreSQL]
  │                           └→ SELECT * FROM users WHERE username='mano'
  │                           └→ Returns row with BCrypt hash
  │                                   │
  │                           [DaoAuthenticationProvider]
  │                           └→ passwordEncoder.matches("secret123", "$2a$10$...")
  │                           └→ BCrypt rehashes "secret123" with stored salt
  │                           └→ Compares → matches! → true
  │                                   │
  │                           [UserService.verify()]
  │                           └→ authentication.isAuthenticated() → true
  │                           └→ jwtService.generateToken("mano")
  │                                   │
  │                           [JwtService.generateToken()]
  │                           └→ Builds JWT with:
  │                                  subject: "mano"
  │                                  issuedAt: now
  │                                  expiration: now + 1 hour
  │                           └→ Signs with HMAC-SHA secret key
  │                           └→ Returns "eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiJtYW5vIi4uLn0.SIGNATURE"
  │                                   │
  │  200 OK                           │
  │  Body: "eyJhbGciOiJIUzI1NiJ9..."  │
  │<─────────────────────────────────-│
```

---

# SECTION 13 — JWT THEORY

## What Is a JWT?

JWT stands for **JSON Web Token** (pronounced "jot").

It is a **compact, URL-safe, self-contained** token that carries claims (pieces of information) in a signed format.

**Self-contained** means the token itself contains all the information needed to verify who the user is. The server doesn't need to query the database on every request.

---

## JWT Structure

A JWT looks like this:

```
eyJhbGciOiJIUzM4NCJ9.eyJzdWIiOiJtYW5vIiwiaWF0IjoxNzE3NTk3MDAwLCJleHAiOjE3MTc2MDA2MDB9.SIGNATURE_HERE
```

It has THREE parts, separated by dots:

```
HEADER.PAYLOAD.SIGNATURE
```

### Part 1 — Header

```json
{
  "alg": "HS256",
  "typ": "JWT"
}
```

Base64URL encoded → `eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9`

- **`alg`**: The signing algorithm. This project uses `HS384` (HMAC-SHA384) — chosen automatically by JJWT based on key length.
- **`typ`**: Always "JWT".

---

### Part 2 — Payload (Claims)

```json
{
  "sub": "mano",
  "iat": 1717597000,
  "exp": 1717600600
}
```

Base64URL encoded → `eyJzdWIiOiJtYW5vIiwiaWF0Ijox...`

| Claim | Full Name | Meaning |
|---|---|---|
| `sub` | Subject | The user this token is about ("mano") |
| `iat` | Issued At | Unix timestamp when token was created |
| `exp` | Expiration | Unix timestamp when token expires (iat + 3600 seconds = 1 hour) |
| `nbf` | Not Before | Token invalid before this time |
| `jti` | JWT ID | Unique token identifier (for blacklisting) |

> **Important Security Note:** The payload is Base64URL **encoded**, NOT encrypted. Anyone can decode it and read the claims. **Never put sensitive data (passwords, PII) in JWT payload.**

---

### Part 3 — Signature

```
HMACSHA256(
    base64UrlEncode(header) + "." + base64UrlEncode(payload),
    secretKey
)
```

The signature is created by:
1. Concatenating encoded header + "." + encoded payload
2. Running HMAC-SHA algorithm with the secret key
3. The result is Base64URL encoded

**Purpose of the signature:** It ensures the token was NOT tampered with. If anyone modifies even a single character in the header or payload, the signature won't match → token is rejected.

---

## Why JWT Provides Security

```
ATTACKER'S ATTEMPT TO FORGE A TOKEN:

1. Attacker reads the payload (it's just Base64): 
   {"sub": "admin", "exp": 9999999999}

2. Attacker modifies it to extend expiry or change username:
   {"sub": "admin", "exp": 99999999999999}

3. Attacker re-encodes the payload

4. Attacker does NOT have the secret key → cannot generate valid signature

5. Server receives token → computes expected signature → MISMATCH → REJECTED

✅ Token forgery is mathematically infeasible without the secret key.
```

---

## Stateless Authentication with JWT

```
Traditional Session:          JWT Stateless:
  ┌────────────────┐            ┌────────────────┐
  │    SERVER      │            │    SERVER      │
  │                │            │                │
  │  Session Store │            │  No storage!   │
  │  "abc123" →    │            │                │
  │    userId: 5   │            │  Just a secret │
  │  "xyz789" →    │            │  key to verify │
  │    userId: 8   │            │  tokens        │
  └────────────────┘            └────────────────┘
  
  Server must store state.      Server stores nothing.
  Doesn't scale easily.         Scales infinitely.
```

---

# SECTION 14 — JWTSERVICE

## The Full Class

```java
@Service
public class JwtService {
    private final String SECRET = "mySuperSecretKeyMySuperSecretKeyMySuperSecretKey";

    public SecretKey getSigningKey() {
        return Keys.hmacShaKeyFor(SECRET.getBytes());
    }

    public String generateToken(String username) {
        return Jwts.builder()
                .subject(username)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 1000 * 60 * 60))
                .signWith(getSigningKey())
                .compact();
    }

    public String extractUsername(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload()
                .getSubject();
    }

    public boolean validateToken(String token) {
        try {
            Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
```

---

## Method Deep Dives

### `getSigningKey()`

```java
public SecretKey getSigningKey() {
    return Keys.hmacShaKeyFor(SECRET.getBytes());
}
```

- `SECRET.getBytes()` — converts the string to a `byte[]`
- `Keys.hmacShaKeyFor(bytes)` — creates a `SecretKey` suitable for HMAC-SHA algorithms
- JJWT automatically selects `HS256`, `HS384`, or `HS512` based on key length

**Production warning:** The secret is hardcoded here. In production, this MUST come from environment variables or a secrets manager:
```java
@Value("${jwt.secret}")
private String SECRET;
```

---

### `generateToken(String username)`

```java
return Jwts.builder()
        .subject(username)          // Claims: sub = "mano"
        .issuedAt(new Date())       // Claims: iat = current timestamp
        .expiration(new Date(       // Claims: exp = current + 1 hour
            System.currentTimeMillis() + 1000 * 60 * 60
        ))
        .signWith(getSigningKey())  // Signs with HMAC secret
        .compact();                 // Builds the final token string
```

**Expiration math:**
- `1000` milliseconds = 1 second
- `1000 * 60` = 1 minute
- `1000 * 60 * 60` = 1 hour

**`compact()`** — This method serializes everything into the final `header.payload.signature` string.

---

### `extractUsername(String token)`

```java
return Jwts.parser()
        .verifyWith(getSigningKey())     // Set the key to verify signature
        .build()                         // Build the parser
        .parseSignedClaims(token)        // Parse AND verify signature
        .getPayload()                    // Get the Claims object
        .getSubject();                   // Get the "sub" claim value
```

**`parseSignedClaims(token)` does TWO things at once:**
1. Verifies the signature (throws exception if invalid)
2. Parses the payload into a `Claims` object

If signature verification fails → throws `JwtException` → propagates up.

---

### `validateToken(String token)`

```java
public boolean validateToken(String token) {
    try {
        Jwts.parser()
            .verifyWith(getSigningKey())
            .build()
            .parseSignedClaims(token);
        return true;
    } catch (Exception e) {
        return false;
    }
}
```

**Catches ALL of:**
- `ExpiredJwtException` — token expired (past `exp` claim)
- `MalformedJwtException` — token is not well-formed
- `SignatureException` — signature doesn't match (tampered token)
- `UnsupportedJwtException` — token algorithm not supported
- `IllegalArgumentException` — null or empty token

**Returns `false` for all error cases** — the calling code (`JwtFilter`) handles what to do next.

---

# SECTION 15 — JWTFILTER

## The Most Important Class in the Project

```java
@Component
public class JwtFilter extends OncePerRequestFilter {

    @Autowired
    private MyUserDetailsService userDetailsService;

    private final JwtService jwtService;

    JwtFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain)
            throws ServletException, IOException {

        // STEP 1: Read the Authorization header
        String authHeader = request.getHeader("Authorization");

        // STEP 2: Check if header exists and starts with "Bearer "
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        // STEP 3: Extract the token (remove "Bearer " prefix)
        String token = authHeader.substring(7);

        // STEP 4: Validate the token
        if (!jwtService.validateToken(token)) {
            filterChain.doFilter(request, response);
            return;
        }

        // STEP 5: Extract username from token
        String username = jwtService.extractUsername(token);

        // STEP 6: Check if context is already populated
        if (SecurityContextHolder.getContext().getAuthentication() == null) {

            // STEP 7: Load UserDetails from database
            UserDetails userDetails = userDetailsService.loadUserByUsername(username);

            // STEP 8: Create an authenticated token
            UsernamePasswordAuthenticationToken authToken =
                new UsernamePasswordAuthenticationToken(
                    userDetails,                   // principal
                    null,                          // credentials (no longer needed)
                    userDetails.getAuthorities()   // authorities
                );

            // STEP 9: Set in SecurityContextHolder
            SecurityContextHolder.getContext().setAuthentication(authToken);
        }

        // STEP 10: Continue the filter chain
        filterChain.doFilter(request, response);
    }
}
```

---

## `OncePerRequestFilter` — Why This Base Class?

In a Servlet container, a filter can theoretically be invoked **multiple times** per request (e.g., in forwarded/included requests). `OncePerRequestFilter` guarantees `doFilterInternal()` is called **exactly once per HTTP request**.

This is critical for security filters — you don't want JWT validation happening multiple times or getting confused by request forwarding.

---

## Line-by-Line Explanation

### STEP 1: `String authHeader = request.getHeader("Authorization")`

HTTP requests can carry data in **headers**. The `Authorization` header is the standard for carrying authentication credentials in HTTP.

**Example HTTP request:**
```
GET /hello HTTP/1.1
Host: localhost:8080
Authorization: Bearer eyJhbGciOiJIUzM4NCJ9...
```

`request.getHeader("Authorization")` reads this header value. If no `Authorization` header exists, returns `null`.

---

### STEP 2: `if (authHeader == null || !authHeader.startsWith("Bearer "))`

**Why check for null?** If no header exists (e.g., a request to `/auth/login`), we should NOT try to validate a token — just pass the request through.

**Why `startsWith("Bearer ")`?**  
The `Authorization` header has different schemes:
- `Bearer <token>` — OAuth2/JWT (what we use)
- `Basic <base64>` — HTTP Basic auth
- `Digest <...>` — HTTP Digest auth

We only handle `Bearer` scheme. The space after "Bearer" is part of the format (RFC 6750).

**`filterChain.doFilter(request, response)` + `return`:**  
Pass request to the next filter and exit THIS filter. The request continues its journey. For `/auth/login`, this means Spring will let it through to the controller.

---

### STEP 3: `String token = authHeader.substring(7)`

`"Bearer "` is exactly 7 characters (including the space). `substring(7)` removes those first 7 characters, leaving only the JWT token string.

```
"Bearer eyJhbGciOiJIUzM4NCJ9..."
         ^
         index 7
         
"eyJhbGciOiJIUzM4NCJ9..."  ← result
```

---

### STEP 4: `if (!jwtService.validateToken(token))`

Validate the token before using it. If it's expired, malformed, or has an invalid signature:
- Pass through to next filter
- Return from this filter
- The `AuthorizationFilter` downstream will see no authentication in context → return `401`

---

### STEP 5: `String username = jwtService.extractUsername(token)`

Parse the `sub` (subject) claim from the JWT payload. This gives us "mano" (or whoever logged in).

---

### STEP 6: `if (SecurityContextHolder.getContext().getAuthentication() == null)`

**Why check if authentication is already set?**  
In rare cases (e.g., multiple authentication mechanisms), authentication might already be set. We don't want to overwrite it. More importantly, this is an **idempotency guard** — if somehow the filter ran twice, we wouldn't redo the work.

---

### STEP 7: `UserDetails userDetails = userDetailsService.loadUserByUsername(username)`

Load the user from the database. This verifies:
1. The user actually exists (not deleted after token was issued)
2. Gets current `getAuthorities()`, `isEnabled()`, etc.

**Why go to the database here?** The JWT only contains the username. The latest role assignments, account status (locked/enabled), etc., are in the database. This call ensures we have the most current data.

---

### STEP 8: Creating `UsernamePasswordAuthenticationToken`

```java
UsernamePasswordAuthenticationToken authToken =
    new UsernamePasswordAuthenticationToken(
        userDetails,                   // principal: the authenticated user
        null,                          // credentials: null (no password in JWT flow)
        userDetails.getAuthorities()   // authorities: roles/permissions
    );
```

**Three-argument constructor:** This specific constructor (with authorities as the third argument) creates an **AUTHENTICATED** token. Spring Security marks it as authenticated by setting `authenticated = true` internally.

**Why `null` for credentials?** After JWT validation, we don't need the password. Including it would be a security risk (password exposure in memory/logs).

---

### STEP 9: `SecurityContextHolder.getContext().setAuthentication(authToken)`

Places the authentication object into the `SecurityContextHolder`. This is how Spring Security knows "the current user is `mano` and is authenticated."

Every subsequent filter and the controller itself can call `SecurityContextHolder.getContext().getAuthentication()` to know who the user is.

---

### STEP 10: `filterChain.doFilter(request, response)`

Continue to the next filter in the chain. This is the **most important line** — without it, the request dies here and never reaches the controller.

---

## JwtFilter Request Lifecycle Diagram

```
HTTP Request Arrives
        │
        ▼
┌─────────────────────────────┐
│         JwtFilter           │
│                             │
│  authHeader = getHeader()   │
│         │                   │
│         ▼                   │
│   Is null or no "Bearer "?  │
│   YES → pass through        │
│   NO ↓                      │
│                             │
│  token = substring(7)       │
│         │                   │
│         ▼                   │
│  validateToken(token)?      │
│  NO → pass through          │
│  YES ↓                      │
│                             │
│  username = extractUsername │
│         │                   │
│         ▼                   │
│  Context already set?       │
│  YES → skip to continue     │
│  NO ↓                       │
│                             │
│  userDetails = loadBy...    │
│         │                   │
│         ▼                   │
│  authToken = UPAT(...)      │
│         │                   │
│         ▼                   │
│  setAuthentication(token)   │
│         │                   │
│         ▼                   │
│  filterChain.doFilter()     │
└─────────────────────────────┘
        │
        ▼
[AuthorizationFilter]
        │
        ▼
[DispatcherServlet → Controller]
```

---

# SECTION 16 — SECURITYCONTEXTHOLDER

## What Is It?

`SecurityContextHolder` is a **thread-local storage** that holds the security information (authentication) for the **current user's request**.

**Real-world analogy:**  
Imagine every employee in a building has a personal badge reader near their desk. When they badge in, their ID is recorded at their desk station. Any system in the office can check "who is at desk 42 right now?" without re-verifying the badge.

`SecurityContextHolder` = the badge reader station for the current request thread.

---

## The Hierarchy

```
SecurityContextHolder
        │
        │ holds (thread-local)
        ▼
SecurityContext
        │
        │ holds
        ▼
Authentication
        │
        ├── principal (who: UserPrincipal object)
        ├── credentials (password: null after authentication)
        ├── authorities (what: list of GrantedAuthority)
        └── authenticated (boolean: true)
```

---

## Key Methods

```java
// Get the current security context:
SecurityContext context = SecurityContextHolder.getContext();

// Get the current authentication (who is logged in?):
Authentication auth = context.getAuthentication();

// Set authentication (mark user as authenticated):
context.setAuthentication(authToken);

// Clear authentication (on logout):
SecurityContextHolder.clearContext();

// Get the current user's principal:
Object principal = auth.getPrincipal();
// Cast to UserDetails:
UserDetails userDetails = (UserDetails) auth.getPrincipal();
// Get username:
String username = userDetails.getUsername();
```

---

## Thread-Local Storage

Each HTTP request runs in its own thread. `SecurityContextHolder` uses `ThreadLocal` — meaning each thread gets its own copy of the security context.

```
Thread 1 (User: mano)     Thread 2 (User: admin)
    │                          │
    │ SecurityContext:          │ SecurityContext:
    │  auth = "mano"           │  auth = "admin"
    │                          │
    │ (completely isolated)     │ (completely isolated)
```

This is why setting authentication in `JwtFilter` is visible to the controller — they run in the same thread.

---

# SECTION 17 — USERNAMEPASSWORDAUTHENTICATIONTOKEN

## What Is It?

`UsernamePasswordAuthenticationToken` is a concrete implementation of the `Authentication` interface. It represents an authentication request or an authenticated user.

---

## Two Different Constructors — Critical Distinction

### During LOGIN (in UserService)

```java
new UsernamePasswordAuthenticationToken(
    loginRequest.getUsername(),   // principal (just a String username)
    loginRequest.getPassword()    // credentials (raw password)
)
```

**Two-argument constructor** → `authenticated = false`

This is an **unauthenticated** request object. It's saying "I'm claiming to be this user, please verify me." Passed to `authenticationManager.authenticate()`.

---

### During JWT VALIDATION (in JwtFilter)

```java
new UsernamePasswordAuthenticationToken(
    userDetails,                   // principal (full UserDetails object)
    null,                          // credentials (null — already verified via JWT)
    userDetails.getAuthorities()   // authorities (roles)
)
```

**Three-argument constructor** → `authenticated = true`

This is an **authenticated** token. It's saying "I already verified this user via JWT, mark them as logged in." Placed directly in `SecurityContextHolder`.

---

## The Difference Visualized

```
LOGIN FLOW:
UPAT("mano", "rawPassword")   ← unauthenticated (2 args)
         │
         ▼ authenticationManager.authenticate()
UPAT(userDetails, null, [])   ← authenticated (3 args)
         │
         ▼ returned from authenticate()
   (discarded — we only care that it succeeded)

JWT FLOW:
JWT Token → validates → extracts "mano"
         │
         ▼ we manually construct
UPAT(userDetails, null, [])   ← authenticated (3 args)
         │
         ▼ setAuthentication()
   SecurityContextHolder       ← persisted for this request
```

---

## The `Authentication` Interface

```java
public interface Authentication extends Principal, Serializable {
    Collection<? extends GrantedAuthority> getAuthorities();
    Object getCredentials();     // password or null
    Object getDetails();         // additional details (IP, etc.)
    Object getPrincipal();       // the user object
    boolean isAuthenticated();   // true/false
    void setAuthenticated(boolean isAuthenticated);
}
```

---

# SECTION 18 — COMPLETE REQUEST LIFECYCLE

## LOGIN FLOW — End to End

```
CLIENT                    FILTER CHAIN              SPRING COMPONENTS
   │                           │                           │
   │  POST /auth/login         │                           │
   │  {"username":"mano",      │                           │
   │   "password":"pass"}      │                           │
   │──────────────────────────>│                           │
   │                           │                           │
   │                     [JwtFilter]                       │
   │                     No Authorization header           │
   │                     → filterChain.doFilter()          │
   │                           │                           │
   │                     [AuthorizationFilter]              │
   │                     /auth/login → permitAll()         │
   │                     → passes through                  │
   │                           │                           │
   │                     [DispatcherServlet]                │
   │                     → authController.login()          │
   │                           │                           │
   │                           │──────────────────────────>│
   │                           │          [UserService.verify()]
   │                           │          authMgr.authenticate(UPAT)
   │                           │                           │
   │                           │          [DaoAuthenticationProvider]
   │                           │          loadUserByUsername("mano")
   │                           │                           │
   │                           │          [MyUserDetailsService]
   │                           │          userRepo.findByUsername()
   │                           │                           │
   │                           │          [PostgreSQL]
   │                           │          SELECT * WHERE username='mano'
   │                           │          ← Users entity
   │                           │                           │
   │                           │          [DaoAuthenticationProvider]
   │                           │          passwordEncoder.matches(...)
   │                           │          ← true                    
   │                           │                           │
   │                           │          [UserService.verify()]
   │                           │          jwtService.generateToken("mano")
   │                           │                           │
   │                           │          [JwtService]
   │                           │          Jwts.builder()...compact()
   │                           │          ← "eyJhbGciOiJIUzM4NCJ9..."
   │                           │<──────────────────────────│
   │                           │                           │
   │  200 OK                   │                           │
   │  "eyJhbGciOiJIUzM4NCJ9..."│                           │
   │<──────────────────────────│                           │
```

---

## PROTECTED REQUEST FLOW — End to End

```
CLIENT                    FILTER CHAIN              SPRING COMPONENTS
   │                           │                           │
   │  GET /hello               │                           │
   │  Authorization:           │                           │
   │   Bearer eyJhbGci...      │                           │
   │──────────────────────────>│                           │
   │                           │                           │
   │                     [JwtFilter]                       │
   │                     authHeader = "Bearer eyJhbGci..."│
   │                     token = "eyJhbGci..."            │
   │                           │                           │
   │                           │──────────────────────────>│
   │                           │          [JwtService.validateToken()]
   │                           │          Jwts.parser()...parseSignedClaims()
   │                           │          ← true (valid)
   │                           │<──────────────────────────│
   │                           │                           │
   │                           │──────────────────────────>│
   │                           │          [JwtService.extractUsername()]
   │                           │          Claims.getSubject()
   │                           │          ← "mano"
   │                           │<──────────────────────────│
   │                           │                           │
   │                           │  SecurityContext empty?   │
   │                           │  YES →                    │
   │                           │──────────────────────────>│
   │                           │          [MyUserDetailsService]
   │                           │          loadUserByUsername("mano")
   │                           │          ← UserPrincipal(Users)
   │                           │<──────────────────────────│
   │                           │                           │
   │                           │  UPAT(userDetails,null,[])│
   │                           │  setAuthentication(token) │
   │                           │  (SecurityContext populated)
   │                           │                           │
   │                     [AuthorizationFilter]              │
   │                     /hello → anyRequest → authenticated│
   │                     SecurityContext has auth → ALLOW  │
   │                           │                           │
   │                     [DispatcherServlet]                │
   │                     → UserController.sayHello()       │
   │                           │                           │
   │  200 OK                   │                           │
   │  "Hello Manoharan"        │                           │
   │<──────────────────────────│                           │
```

---

# SECTION 19 — COMMON ERRORS

## 1. `401 Unauthorized` on a Protected Endpoint

**Cause:** No `Authorization` header, or empty/malformed token.  
**Fix:** Ensure the request includes `Authorization: Bearer <token>`.

---

## 2. `401 Unauthorized` — User Not Found

**Root cause:** Token is valid but the username in the token doesn't exist in the database.  
**How it happens:**  
- User was deleted after their token was issued  
- Token subject was manually tampered  
- Wrong database environment  

**Fix:** Ensure user exists in the database. In `loadUserByUsername()`, the `UsernameNotFoundException` triggers a `401`.

---

## 3. `401 Unauthorized` — Password Mismatch

**Root cause:** `authenticationManager.authenticate()` calls `passwordEncoder.matches()` which returns `false`.  
**Possible causes:**  
- Wrong password provided at login  
- Password in DB was not BCrypt-encoded (plain text stored) → `matches()` always returns false  

**Fix:**  
1. Verify `UserService.register()` encodes the password: `user.setPassword(passwordEncoder.encode(...))`  
2. Check the `password` column in the DB — it should start with `$2a$10$`

---

## 4. `io.jsonwebtoken.ExpiredJwtException`

**Root cause:** Token's `exp` claim is in the past.  
**Fix:**  
- Login again to get a fresh token  
- For production: implement refresh token flow  

**In `JwtFilter`:** `validateToken()` catches this and returns `false` → request continues without authentication → `401`.

---

## 5. `io.jsonwebtoken.security.SignatureException`

**Root cause:** Token signature doesn't match — either the secret key changed, or the token was tampered.  
**Fix:**  
- Ensure `SECRET` in `JwtService` is consistent across restarts  
- Don't manually decode and re-encode the JWT  

---

## 6. Missing `Authorization` Header

**Root cause:** Client sends request without the `Authorization` header.  
**Fix:** Client code must include: `Authorization: Bearer <token>`

In Postman: Authorization tab → Bearer Token → paste token.

---

## 7. Missing "Bearer " Prefix

**Root cause:** Client sends `Authorization: eyJhbGci...` instead of `Authorization: Bearer eyJhbGci...`  
**Fix:** Always include "Bearer " (with space) before the token.

**In JwtFilter:**
```java
if (authHeader == null || !authHeader.startsWith("Bearer ")) {
    filterChain.doFilter(request, response);
    return;  // ← passes through, no auth set
}
```
Request proceeds without authentication → `401`.

---

## 8. Missing Filter Registration

**Root cause:** `JwtFilter` is not added to the `SecurityFilterChain`.  
**Fix:** Ensure this line is in `SecurityConfig`:
```java
http.addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
```

Without this, every request to protected endpoints gets `401` even with valid token (context is never set).

---

## 9. `NoSuchBeanDefinitionException: AuthenticationManager`

**Root cause:** `AuthenticationManager` bean not exposed in `SecurityConfig`.  
**Fix:** Add the bean:
```java
@Bean
public AuthenticationManager authenticationManager(AuthenticationConfiguration config) throws Exception {
    return config.getAuthenticationManager();
}
```

---

## 10. `StackOverflowError` or Circular Dependency

**Root cause:** `SecurityConfig` autowires `JwtFilter`, which autowires `UserDetailsService`, which may somehow depend on `SecurityConfig`.  
**Fix:** Ensure no circular dependency. Use constructor injection and `@Lazy` if needed.

---

# SECTION 20 — DEBUGGING GUIDE

## Where to Put Breakpoints and What to Inspect

### 1. `UserService.verify()` — Line 42

```java
Authentication authentication = authenticationManager.authenticate(...);
// ↑ BREAKPOINT HERE
```

**Inspect:**  
- `loginRequest.getUsername()` — is username correct?  
- `loginRequest.getPassword()` — is raw password correct?  
- `authentication` — is it not null? `isAuthenticated()` returns true?

---

### 2. `MyUserDetailsService.loadUserByUsername()` — Line 25

```java
Users user = userRepo.findByUsername(username);
// ↑ BREAKPOINT HERE
```

**Inspect:**  
- `username` parameter — is it what you expect?  
- `user` — is it null? If null, username doesn't exist in DB  
- `user.getPassword()` — does it start with `$2a$`? If not, it's stored as plain text (bug!)

---

### 3. `JwtService.validateToken()` — Line 67

```java
Jwts.parser()
    .verifyWith(getSigningKey())
    .build()
    .parseSignedClaims(token);
// ↑ BREAKPOINT ON try block
```

**Inspect:**  
- `token` — is it the complete JWT string?  
- Step through — does it throw? What exception?  
- `getSigningKey()` — is the secret key consistent?

---

### 4. `JwtFilter.doFilterInternal()` — Multiple Breakpoints

```java
String authHeader = request.getHeader("Authorization");
// BREAKPOINT 1: Is authHeader null? Correct format?

String token = authHeader.substring(7);
// BREAKPOINT 2: Is token the pure JWT string?

if (!jwtService.validateToken(token)) {
// BREAKPOINT 3: Is it entering this block? (means token invalid)

String username = jwtService.extractUsername(token);
// BREAKPOINT 4: Is username "mano"?

SecurityContextHolder.getContext().setAuthentication(authToken);
// BREAKPOINT 5: Is authToken properly created?
```

---

### 5. `SecurityConfig.securityFilterChain()` — Not Really a Breakpoint Location

This runs at startup, not per-request. Instead, add a log:
```java
log.info("Security filter chain configured");
```

To verify `JwtFilter` is registered, add logging to `JwtFilter` constructor.

---

## Useful Debugging Techniques

```yaml
# application.properties — Enable Spring Security debug logging:
logging.level.org.springframework.security=DEBUG
logging.level.me.mano.springSecurity=DEBUG
```

This will log every filter invocation, every authorization decision, every exception — extremely verbose but invaluable for debugging.

---

# SECTION 21 — INTERVIEW QUESTIONS

## 50+ Spring Security Interview Questions & Answers

---

### Authentication & Authorization

**Q1: What is the difference between Authentication and Authorization?**  
**A:** Authentication is verifying WHO you are (login). Authorization is deciding WHAT you can do (access control). Authentication always happens before authorization.

**Q2: What happens if a user is authenticated but not authorized?**  
**A:** Spring Security returns `403 Forbidden` (not `401`). `401` means not authenticated; `403` means authenticated but lacks permission.

**Q3: In this project, what roles are defined?**  
**A:** None currently. `UserPrincipal.getAuthorities()` returns `Collections.emptyList()`. Every authenticated user has identical access.

---

### UserDetails

**Q4: What is `UserDetails` and why does it exist?**  
**A:** `UserDetails` is a Spring Security interface that defines the contract for a user object. It exists because Spring Security doesn't know your entity structure — it needs a universal interface to work with regardless of your database schema.

**Q5: What are the seven methods of `UserDetails`?**  
**A:** `getUsername()`, `getPassword()`, `getAuthorities()`, `isAccountNonExpired()`, `isAccountNonLocked()`, `isCredentialsNonExpired()`, `isEnabled()`.

**Q6: What happens if `isEnabled()` returns `false`?**  
**A:** Spring Security throws `DisabledException` and the user cannot log in even with correct credentials.

**Q7: What is the difference between `isAccountNonLocked()` and `isEnabled()`?**  
**A:** `isEnabled()` is a permanent disable (e.g., account never verified). `isAccountNonLocked()` is a temporary lock (e.g., too many failed attempts, resets after 30 minutes).

---

### UserPrincipal

**Q8: Why do we need `UserPrincipal` if we already have the `Users` entity?**  
**A:** `UserPrincipal` is an Adapter. It wraps `Users` and implements `UserDetails`, translating YOUR entity's field names to what Spring Security expects. Spring Security never directly uses `Users`.

**Q9: What design pattern does `UserPrincipal` implement?**  
**A:** The **Adapter pattern** — it adapts the `Users` interface to the `UserDetails` interface.

**Q10: Why does `getAuthorities()` return an empty list?**  
**A:** The project doesn't implement role-based access control yet. Every user has the same access level. It's a planned future enhancement.

---

### UserDetailsService

**Q11: What is `UserDetailsService` and what method does it have?**  
**A:** An interface with a single method `loadUserByUsername(String username)`. It tells Spring Security how to load a user from your data source.

**Q12: What happens if `loadUserByUsername()` throws `UsernameNotFoundException`?**  
**A:** `AuthenticationManager` catches it and translates it to an `AuthenticationException`, resulting in `401 Unauthorized`. The error message is NOT sent to the client.

**Q13: Can `loadUserByUsername()` use an email instead of username?**  
**A:** Yes! The method name says "username" but it's just the unique identifier. You can use email, phone number, or any unique field.

---

### AuthenticationManager

**Q14: What does `AuthenticationManager.authenticate()` do?**  
**A:** It receives an `Authentication` token (unverified), loads the user via `UserDetailsService`, verifies the password via `PasswordEncoder`, and returns a verified `Authentication` object (or throws exception).

**Q15: What is `DaoAuthenticationProvider`?**  
**A:** The default `AuthenticationProvider` implementation. It uses `UserDetailsService` to load the user and `PasswordEncoder` to verify the password.

**Q16: Why do we expose `AuthenticationManager` as a `@Bean`?**  
**A:** By default it's not exposed. We expose it so `UserService` can `@Autowired` it. Without the `@Bean` declaration, Spring throws `NoSuchBeanDefinitionException`.

---

### JWT

**Q17: What does JWT stand for and what are its three parts?**  
**A:** JSON Web Token. Three parts: Header (algorithm info), Payload (claims), Signature (HMAC of header+payload). Separated by dots.

**Q18: Is the JWT payload encrypted?**  
**A:** NO! It is only Base64URL **encoded**. Anyone can decode and read it. Never put sensitive data (passwords, SSNs) in JWT payload.

**Q19: What is the `sub` claim?**  
**A:** Subject — identifies who the token is about. In this project, it's the username (e.g., "mano").

**Q20: What is the `exp` claim?**  
**A:** Expiration time — Unix timestamp after which the token is invalid. In this project: `iat + 3600000ms = 1 hour`.

**Q21: How does JWT prevent token tampering?**  
**A:** The signature is HMAC-SHA of the header+payload using a secret key. If anyone modifies the payload, the signature won't match when the server recomputes it → token rejected.

**Q22: What is the difference between JWT signing and JWT encryption?**  
**A:** Signing (JWS) — anyone can read the payload, but only the key holder can create a valid signature. Encryption (JWE) — payload is encrypted and cannot be read without the key. This project uses signing only.

**Q23: What happens when a JWT token expires?**  
**A:** `JwtService.validateToken()` catches `ExpiredJwtException` and returns `false`. `JwtFilter` doesn't set authentication in context. `AuthorizationFilter` returns `401`.

**Q24: Why is there a secret key in `JwtService`?**  
**A:** The secret key is used to create and verify the HMAC signature. Only the server knows this key. Anyone can create JWT data, but without the key, they can't create a valid signature.

---

### JwtFilter

**Q25: Why does `JwtFilter` extend `OncePerRequestFilter`?**  
**A:** To guarantee the filter runs exactly once per HTTP request, even in cases of request forwarding/inclusion in the Servlet container.

**Q26: What is `filterChain.doFilter(request, response)`?**  
**A:** It passes the request/response to the next filter in the chain. Without calling it, the request dies — no controller is ever reached.

**Q27: Why do we call `filterChain.doFilter()` and `return` when there's no auth header?**  
**A:** Because the request might be to a public endpoint (`/auth/login`) that doesn't need authentication. We just pass it through. The `AuthorizationFilter` downstream decides if it's allowed.

**Q28: What does `authHeader.substring(7)` do?**  
**A:** Removes the "Bearer " prefix (7 characters including the space) to get just the raw JWT token string.

**Q29: Why do we check `SecurityContextHolder.getContext().getAuthentication() == null`?**  
**A:** Guard against re-setting authentication if already populated (idempotency). Prevents unnecessary database queries.

---

### SecurityContextHolder

**Q30: What is `SecurityContextHolder`?**  
**A:** A thread-local storage holding the security context (authentication info) for the current request's thread.

**Q31: What storage strategy does `SecurityContextHolder` use by default?**  
**A:** `MODE_THREADLOCAL` — each thread gets its own isolated `SecurityContext`.

**Q32: How do you get the currently logged-in username in a controller?**  
**A:**
```java
String username = SecurityContextHolder.getContext()
    .getAuthentication()
    .getName();
```

---

### BCrypt

**Q33: What is BCrypt?**  
**A:** A password hashing algorithm that includes salting and a configurable work factor (cost), making brute-force attacks computationally expensive.

**Q34: Can you decrypt a BCrypt hash?**  
**A:** No. BCrypt is one-way (hash function). You can only verify by re-hashing with the same salt.

**Q35: Why does `passwordEncoder.encode("password")` return a different value each time?**  
**A:** Because a new cryptographically random salt is generated each invocation.

**Q36: What does the `10` mean in `new BCryptPasswordEncoder(10)`?**  
**A:** The strength/work factor. BCrypt performs `2^10 = 1024` rounds of hashing. Higher = more secure but slower.

**Q37: What does `passwordEncoder.matches(raw, encoded)` do internally?**  
**A:** Extracts the salt from the stored hash, re-hashes the raw password with the same salt, and compares to the stored hash.

---

### SecurityConfig

**Q38: Why do we disable CSRF?**  
**A:** CSRF attacks require cookies for cross-site requests. Stateless JWT APIs don't use cookies — the JWT is sent via Authorization header. No cookies = no CSRF risk.

**Q39: What does `SessionCreationPolicy.STATELESS` mean?**  
**A:** Instructs Spring Security to never create or use HTTP sessions. Every request must carry its own authentication token.

**Q40: What is the filter chain order? Where does JwtFilter sit?**  
**A:** JwtFilter runs BEFORE `UsernamePasswordAuthenticationFilter`. This ensures authentication is set in the context before Spring's own filters check for authorization.

**Q41: What is `permitAll()` vs `authenticated()`?**  
**A:** `permitAll()` allows access without any authentication. `authenticated()` requires a valid, logged-in user.

**Q42: Why is order important in `authorizeHttpRequests()`?**  
**A:** Rules are evaluated top-to-bottom, first match wins. Public routes must be declared BEFORE `anyRequest().authenticated()`.

---

### UsernamePasswordAuthenticationToken

**Q43: What is the difference between the 2-arg and 3-arg constructors of UPAT?**  
**A:** 2-arg (`principal, credentials`) = unauthenticated token (for login request). 3-arg (`principal, credentials, authorities`) = authenticated token (after verification).

**Q44: Why is `credentials` set to `null` in the JWT authentication flow?**  
**A:** After JWT validation, the password is no longer needed. Setting it to null avoids unnecessary exposure of credentials in memory.

---

### Architecture

**Q45: What is the Spring Security filter chain?**  
**A:** A series of `Filter` objects that process every HTTP request before it reaches the controller. Each filter can inspect, modify, or reject the request.

**Q46: What is the role of `DispatcherServlet` in this architecture?**  
**A:** It's the front controller for Spring MVC. After the security filter chain passes the request, `DispatcherServlet` routes it to the correct `@RestController` method.

**Q47: What happens during application startup related to Spring Security?**  
**A:** Spring processes `SecurityConfig`, creates the `SecurityFilterChain` bean, registers all filters (including `JwtFilter`), and configures the `AuthenticationManager` with `MyUserDetailsService` and `BCryptPasswordEncoder`.

**Q48: Why is `UserPrincipal` not a Spring-managed bean (`@Component`)?**  
**A:** It's created manually (`new UserPrincipal(user)`) in `MyUserDetailsService`. It holds per-user state (the `Users` entity). Making it a singleton bean wouldn't make sense — each user needs their own instance.

**Q49: What is `JpaRepository<Users, Long>`? What does the `Long` represent?**  
**A:** The generic parameters are `<EntityType, PrimaryKeyType>`. `Long` matches the `@Id private Long id` field in `Users`.

**Q50: How does Spring Data JPA implement `UserRepo` without any code?**  
**A:** At runtime, Spring Data JPA creates a proxy class implementing `UserRepo`. Methods like `findByUsername` are parsed by Spring's query derivation mechanism, which generates JPQL/SQL automatically.

**Q51: What is the `@Service` annotation?**  
**A:** A specialization of `@Component`. Marks a class as a service-layer bean. Spring creates a singleton instance and manages it in the IoC container.

**Q52: What does `@Autowired` do?**  
**A:** Instructs Spring to inject a matching bean from the IoC container. Spring finds the bean by type and assigns it to the field/constructor parameter.

**Q53: What is the difference between `@Autowired` on a field vs constructor?**  
**A:** Constructor injection (used for `JwtService` in `UserService` and `JwtFilter`) is preferred — it makes dependencies explicit, supports immutability (`final` fields), and is testable without Spring.

**Q54: What is `@RequestBody`?**  
**A:** Tells Spring to deserialize the HTTP request body (JSON) into the method parameter object using Jackson.

---

# SECTION 22 — FUTURE ENHANCEMENTS

## 1. Roles and Authorities

### Current State

Every user has the same access level. `getAuthorities()` returns an empty list.

### Enhancement: Add Role Field to Users Entity

```java
// Users.java
@Entity
@Data
public class Users {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String username;
    private String email;
    private String password;
    private String role; // ← NEW: "ROLE_ADMIN" or "ROLE_USER"
}
```

### Enhancement: UserPrincipal Returns Roles

```java
@Override
public Collection<? extends GrantedAuthority> getAuthorities() {
    return List.of(new SimpleGrantedAuthority(user.getRole()));
}
```

### Enhancement: Method Security with `@PreAuthorize`

```java
@EnableMethodSecurity  // in SecurityConfig
```

```java
@GetMapping("/admin/users")
@PreAuthorize("hasRole('ADMIN')")
public List<Users> getAllUsers() { ... }

@GetMapping("/profile")
@PreAuthorize("hasRole('USER') or hasRole('ADMIN')")
public Users getProfile() { ... }
```

---

## 2. Refresh Tokens

### Problem with Current System

JWT expires in 1 hour. User must log in again. Poor user experience.

### Solution: Two-Token System

```
Access Token:  Short-lived (15 minutes) - used for API calls
Refresh Token: Long-lived (7 days)      - used ONLY to get new access tokens
```

**Flow:**
```
1. Login → receive accessToken (15min) + refreshToken (7days)
2. API calls use accessToken
3. When accessToken expires → POST /auth/refresh with refreshToken
4. Server validates refreshToken → issues new accessToken
5. User never needs to log in again (until refreshToken expires)
```

---

## 3. Custom Exception Handling

### Current Issue

When authentication fails, Spring returns a generic `401`. The response body is not controlled.

### Enhancement: `AuthenticationEntryPoint`

```java
@Component
public class JwtAuthenticationEntryPoint implements AuthenticationEntryPoint {
    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException {
        response.setContentType("application/json");
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.getWriter().write("""
            {"error": "Unauthorized", "message": "Please provide a valid JWT token"}
        """);
    }
}
```

```java
// In SecurityConfig:
http.exceptionHandling(ex -> ex.authenticationEntryPoint(jwtAuthenticationEntryPoint));
```

---

## 4. Production Security Best Practices

### Store Secret Key in Environment

```properties
# application.properties
jwt.secret=${JWT_SECRET}
jwt.expiration=${JWT_EXPIRATION:3600000}
```

```java
@Value("${jwt.secret}")
private String SECRET;
```

### HTTPS Only

All production APIs MUST use HTTPS. Never send JWT tokens over HTTP.

### Token Blacklisting

Store invalidated tokens (on logout) in Redis. Check blacklist in `JwtFilter`.

### Actuator Security

```java
.requestMatchers("/actuator/health").permitAll()
.requestMatchers("/actuator/**").hasRole("ADMIN")
```

### Password Policy

```java
@Size(min = 8, message = "Password must be at least 8 characters")
@Pattern(regexp = ".*[A-Z].*", message = "Must contain uppercase")
private String password;
```

### Rate Limiting

Use tools like Bucket4j or Spring Cloud Gateway to limit requests per IP.

---

# SPRING SECURITY MENTAL MODEL

## The Complete Architecture in One Diagram

```
┌─────────────────────────────────────────────────────────────────────┐
│                          SPRING SECURITY                            │
│                                                                     │
│  ┌────────────────────────────────────────────────────────────┐    │
│  │                    FILTER CHAIN                            │    │
│  │                                                            │    │
│  │  ①[JwtFilter]────────────────────────────────────────────  │    │
│  │    │ Read "Authorization: Bearer <token>" header          │    │
│  │    │ Strip "Bearer " → raw JWT token                      │    │
│  │    │ JwtService.validateToken(token) → true/false         │    │
│  │    │ JwtService.extractUsername(token) → "mano"           │    │
│  │    │ UserDetailsService.loadUserByUsername("mano")         │    │
│  │    │ UPAT(userDetails, null, authorities) → authenticated  │    │
│  │    │ SecurityContextHolder.setAuthentication(...)          │    │
│  │    └→ filterChain.doFilter()                              │    │
│  │                                                            │    │
│  │  ②[AuthorizationFilter]──────────────────────────────────  │    │
│  │    │ Is request to /auth/**? → permitAll → pass           │    │
│  │    │ Is SecurityContext populated? → pass                 │    │
│  │    │ Not authenticated? → 401 Unauthorized                │    │
│  │    └→ Controller                                          │    │
│  └────────────────────────────────────────────────────────────┘    │
│                                                                     │
│  ┌─────────────────────────────────────────────────────────────┐   │
│  │                   AUTHENTICATION ENGINE                     │   │
│  │                                                             │   │
│  │  AuthenticationManager (ProviderManager)                   │   │
│  │    └→ DaoAuthenticationProvider                            │   │
│  │           ├→ MyUserDetailsService.loadUserByUsername()      │   │
│  │           │    └→ UserRepo.findByUsername() → PostgreSQL    │   │
│  │           │    └→ new UserPrincipal(user)                  │   │
│  │           └→ BCryptPasswordEncoder.matches()               │   │
│  └─────────────────────────────────────────────────────────────┘   │
│                                                                     │
│  ┌─────────────────────────────────────────────────────────────┐   │
│  │                    JWT ENGINE                               │   │
│  │                                                             │   │
│  │  JwtService                                                 │   │
│  │    ├→ generateToken(username)  → "eyJhbGci..."             │   │
│  │    ├→ validateToken(token)     → true/false                │   │
│  │    └→ extractUsername(token)  → "mano"                    │   │
│  └─────────────────────────────────────────────────────────────┘   │
└─────────────────────────────────────────────────────────────────────┘
```

---

## 10-Minute Interview Revision

### The Two Flows — Memorize This

```
╔══════════════════════════════════════════════════════════════╗
║                     FLOW 1: REGISTRATION                    ║
╠══════════════════════════════════════════════════════════════╣
║  POST /auth/register → Users entity in request body        ║
║  authController → UserService.register()                    ║
║  BCrypt.encode(password) → hashed password                  ║
║  UserRepo.save(user) → PostgreSQL INSERT                    ║
║  Returns saved Users entity with generated ID               ║
╚══════════════════════════════════════════════════════════════╝

╔══════════════════════════════════════════════════════════════╗
║                      FLOW 2: LOGIN                          ║
╠══════════════════════════════════════════════════════════════╣
║  POST /auth/login → LoginRequestDto {username, password}   ║
║  authController → UserService.verify()                      ║
║  AuthManager.authenticate(UPAT("mano","rawPass"))           ║
║  DaoAuthProvider → loadUserByUsername("mano")               ║
║  UserRepo.findByUsername("mano") → Users from DB           ║
║  new UserPrincipal(user) → UserDetails                      ║
║  BCrypt.matches("rawPass", "$2a$10$...") → true             ║
║  Authentication.isAuthenticated() → true                    ║
║  JwtService.generateToken("mano") → JWT token               ║
║  Return JWT to client                                       ║
╚══════════════════════════════════════════════════════════════╝

╔══════════════════════════════════════════════════════════════╗
║               FLOW 3: PROTECTED REQUEST                     ║
╠══════════════════════════════════════════════════════════════╣
║  GET /hello                                                 ║
║  Header: Authorization: Bearer eyJhbGci...                  ║
║                                                              ║
║  [JwtFilter runs first]                                     ║
║  Read header → strip "Bearer " → raw token                  ║
║  JwtService.validateToken(token) → true                     ║
║  JwtService.extractUsername(token) → "mano"                 ║
║  loadUserByUsername("mano") → UserPrincipal                 ║
║  UPAT(principal, null, []) → authenticated token            ║
║  SecurityContextHolder.setAuthentication(token)             ║
║                                                              ║
║  [AuthorizationFilter]                                      ║
║  SecurityContext populated → ALLOW                          ║
║                                                              ║
║  UserController.sayHello() → "Hello Manoharan"              ║
╚══════════════════════════════════════════════════════════════╝
```

---

## Key Classes — One Line Each

| Class | Role |
|---|---|
| `SecurityConfig` | Rules: who can access what + filter chain setup |
| `JwtFilter` | Reads JWT from header, sets auth in SecurityContext |
| `JwtService` | Creates, validates, and parses JWT tokens |
| `MyUserDetailsService` | Loads user from DB for Spring Security |
| `UserPrincipal` | Adapts `Users` entity to `UserDetails` interface |
| `UserService` | Business logic: register (encode+save), login (verify+jwt) |
| `UserRepo` | Database layer: save user, find by username |
| `Users` | JPA entity → maps to `users` table in PostgreSQL |
| `LoginRequestDto` | Shape of login request body |
| `AuthenticationManager` | Verifies credentials via UserDetailsService + PasswordEncoder |
| `SecurityContextHolder` | Thread-local storage of current authenticated user |

---

## The Three Questions Spring Security Asks Every Request

```
1. Who are you?        (Authentication)
   └→ JwtFilter reads the token, sets SecurityContextHolder

2. What do you want?   (The request URL)
   └→ AuthorizationFilter reads the SecurityConfig rules

3. Are you allowed?    (Authorization)
   └→ permitAll()    → YES, go ahead
      authenticated() → Is SecurityContext populated? YES → go ahead; NO → 401
      hasRole("X")   → Check authorities → has it? YES → go ahead; NO → 403
```


---

*Spring Boot 4.1.0 | Java 21 | JJWT 0.12.7 | PostgreSQL*
