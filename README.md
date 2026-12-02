# Musicapp - Backend API

REST API for a music streaming platform, built with Spring Boot 3, Clean Architecture, and PostgreSQL.

## Table of Contents

1. [Overview & Features](#1-overview--features)
2. [Architecture](#2-architecture)
3. [Database Design](#3-database-design)
4. [API Documentation](#4-api-documentation)
5. [Security](#5-security)
6. [Testing & Deployment](#6-testing--deployment)

---

## 1. Overview & Features

### 1.1 Problem and Goals

A music platform has three kinds of users with different needs: listeners who consume content, artists who publish it, and administrators who control its quality. This project models that whole workflow in one backend:

- Listeners discover, stream, and organize music.
- Users can apply to become artists; approved artists upload songs and albums.
- Nothing uploaded by an artist is public until an administrator approves it.

Main technical goals:

- Separate business logic from frameworks (Clean Architecture).
- Enforce role-based access (`USER`, `ARTIST`, `ADMIN`) on every endpoint.
- Do not trust client input for data the server can compute (song duration is read from the MP3 file).
- Keep schema changes versioned and reproducible (Flyway).

### 1.2 Actors and Roles

| Role | Description |
|---|---|
| `USER` | Registered listener: stream, search, playlists, favorites, follows, history. Can apply to become an artist. |
| `ARTIST` | Approved user: all `USER` abilities plus managing albums and uploading songs. |
| `ADMIN` | Moderator: reviews artist applications and uploaded songs. |

### 1.3 Business Workflows

**Artist onboarding**

```
USER submits application (bio, portfolio, avatar)
        -> PENDING
        -> ADMIN approves  -> user becomes ARTIST
        -> ADMIN rejects   -> application rejected
```

**Song publication**

```
ARTIST uploads song (MP3, cover art, lyrics)
        -> server extracts duration from the MP3
        -> song saved as PENDING
        -> ADMIN approves -> PUBLISHED (visible and streamable)
        -> ADMIN rejects  -> REJECTED (with a reason note)
```

### 1.4 Features

**Listener**
- Register, log in, silent token refresh.
- Browse songs, albums, and artists with pagination.
- Search songs, albums, and artists in one request.
- Stream published songs; play count is incremented automatically.
- Time-synchronized lyrics on song detail.
- Playlists (create, update, delete, add/remove songs with order).
- Favorites, artist follows, recently played history.

**Artist**
- Submit and track an artist application.
- Create albums and upload songs (audio, cover art, lyrics).
- Standalone singles are supported (a song does not need an album).

**Admin**
- List and decide on pending artist applications.
- List pending songs, review them, approve or reject with a reason.

**Platform**
- Versioned database migrations (Flyway).
- OpenAPI / Swagger UI.
- Uniform JSON error responses.

### 1.5 Tech Stack

Java 17+, Spring Boot 3.5, Spring Security 6, JJWT, Spring Data JPA / Hibernate, PostgreSQL, Flyway, Cloudinary, mp3agic, Redis (optional), Springdoc OpenAPI, Maven, Lombok, Docker.

---

## 2. Architecture

### 2.1 Layered Design (Clean Architecture)

```
+----------------------------------------------------------+
| Presentation   REST controllers, exception handler,      |
|                CORS and OpenAPI config                   |
+----------------------------+-----------------------------+
                             | DTOs
                             v
+----------------------------------------------------------+
| Application    Use cases, DTOs, mappers                  |
+----------------------------+-----------------------------+
                             | depends on abstractions
                             v
+----------------------------------------------------------+
| Domain         Entities, domain exceptions,              |
|                repository interfaces                     |
+----------------------------^-----------------------------+
                             | implements
+----------------------------------------------------------+
| Infrastructure JPA repositories, JWT/security,           |
|                Cloudinary storage, Redis cache, Flyway   |
+----------------------------------------------------------+
```

The dependency rule: source code dependencies point inward. The domain layer has no Spring or Hibernate imports; infrastructure implements the repository interfaces the domain defines (Dependency Inversion).

### 2.2 Package Structure

```text
com.spotify.spotify_backend
├── domain/            # entities, repository contracts, exceptions
├── application/       # use cases, dto, mapper
├── infrastructure/    # persistence, security, storage, cache
└── presentation/      # controllers, advice, config
```

### 2.3 Request Flow

1. The request reaches `/api/**`.
2. A Spring Security filter validates the JWT and loads the user's role.
3. The controller validates the request DTO (Jakarta Validation) and calls a use case.
4. The use case applies business rules and calls repository/storage interfaces inside a transaction.
5. The result is mapped to a response DTO; errors are converted by a global `@RestControllerAdvice`.

### 2.4 Design Decisions

| Decision | Reason |
|---|---|
| Clean Architecture | Business rules stay testable and independent of the framework and database |
| Stateless JWT access tokens | No server-side session; easy to scale horizontally |
| Media in Cloudinary, metadata in PostgreSQL | Keeps large binaries out of the database; the database stores only URLs and metadata |
| Server-side duration extraction | Prevents wrong or forged duration values from clients |
| Moderation status on songs | Content is reviewed before it becomes public |
| Flyway migrations | Schema is versioned alongside code |
| Redis cache is optional (`CACHE_TYPE`) | Simple local setup; caching can be enabled when needed |

---

## 3. Database Design

PostgreSQL is the primary store; the schema is managed by Flyway migrations (`V1` to `V5`) in `src/main/resources/db/migration/`.

### 3.1 Entity Relationship Diagram

```mermaid
erDiagram
    USERS ||--o| ARTISTS : "has profile"
    USERS ||--o{ ARTIST_APPLICATIONS : submits
    ARTISTS ||--o{ ALBUMS : owns
    ARTISTS ||--o{ SONGS : performs
    ALBUMS ||--o{ SONGS : contains
    USERS ||--o{ PLAYLISTS : creates
    PLAYLISTS ||--o{ PLAYLIST_SONGS : has
    SONGS ||--o{ PLAYLIST_SONGS : "appears in"
    USERS ||--o{ FAVORITES : likes
    SONGS ||--o{ FAVORITES : "liked by"
    USERS ||--o{ ARTIST_FOLLOWS : follows
    ARTISTS ||--o{ ARTIST_FOLLOWS : "followed by"
    USERS ||--o{ RECENTLY_PLAYED : plays
    SONGS ||--o{ RECENTLY_PLAYED : "played in"
```

### 3.2 Main Tables

| Table | Purpose | Key points |
|---|---|---|
| `users` | Accounts | Unique username/email, hashed password, role |
| `artists` | Artist profiles | Linked to a user; bio, avatar |
| `artist_applications` | Artist onboarding requests | Status: pending / approved / rejected |
| `albums` | Albums | Belongs to an artist |
| `songs` | Tracks | Audio URL, cover URL, duration, lyrics, play count, moderation status and reason; `album_id` is nullable (singles, `V5`) |
| `playlists` | User playlists | Belongs to a user |
| `playlist_songs` | Playlist contents | Join table with a position column for ordering |
| `favorites` | Liked songs | Join table user-song |
| `artist_follows` | Follows | Join table user-artist |
| `recently_played` | Playback history | User, song, played-at timestamp |

### 3.3 Design Notes

- **Many-to-many relations** (playlist-song, favorite, follow) use join tables with a composite uniqueness rule to prevent duplicates.
- **Optional album:** a song may exist without an album, so `songs.album_id` is nullable.
- **Moderation state** is stored on the song, and public queries filter on the published status.
- **Binary files are not stored in the database**; only their URLs.
- **Migrations are forward-only and versioned**, so every environment reaches the same schema.

---

## 4. API Documentation

- **Base URL:** `/api`
- **Format:** JSON (multipart for uploads)
- **Interactive docs:** Swagger UI at `/swagger-ui.html`, OpenAPI JSON at `/v3/api-docs` (development)
- **Auth header:** `Authorization: Bearer <access_token>`
- **Pagination:** `page` and `size` query parameters on list endpoints

### 4.1 Authentication

| Method | Endpoint | Description | Access |
|---|---|---|---|
| POST | `/api/auth/register` | Register a new account | Public |
| POST | `/api/auth/login` | Log in, receive access token, set refresh cookie | Public |
| POST | `/api/auth/refresh` | Issue a new access token from the refresh cookie | Cookie |
| POST | `/api/auth/logout` | Log out and clear the refresh cookie | Authenticated |
| GET | `/api/users/me` | Current user profile | Authenticated |

### 4.2 Catalog and Streaming

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/songs` | Paginated song list | Public |
| GET | `/api/songs/{id}` | Song details with lyrics | Public |
| GET | `/api/albums` | Album list | Public |
| GET | `/api/albums/{id}` | Album details and tracks | Public |
| GET | `/api/artists` | Artist list | Public |
| GET | `/api/artists/{id}` | Artist details, top songs, discography | Public |
| GET | `/api/search` | Search songs, albums, and artists | Public |
| GET | `/api/stream/{songId}` | Stream audio and record a play | Public |

### 4.3 User Library

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/favorites/me` | Favorite songs | `USER` |
| POST | `/api/favorites/{songId}` | Like / unlike a song | `USER` |
| GET | `/api/playlists/me` | My playlists | `USER` |
| POST | `/api/playlists` | Create a playlist | `USER` |
| POST | `/api/playlists/{id}/songs` | Add a song to a playlist | `USER` |
| DELETE | `/api/playlists/{id}/songs/{songId}` | Remove a song from a playlist | `USER` |
| POST | `/api/artist-follows/{artistId}` | Follow / unfollow an artist | `USER` |
| GET | `/api/recently-played/me` | Playback history | `USER` |

### 4.4 Artist Studio

| Method | Endpoint | Description | Access |
|---|---|---|---|
| POST | `/api/artist-applications` | Apply to become an artist | `USER` |
| GET | `/api/artist-applications/me` | Check application status | `USER` |
| POST | `/api/artist/songs` | Upload a song (multipart: audio, cover, lyrics) | `ARTIST` |
| POST | `/api/artist/albums` | Create an album | `ARTIST` |

### 4.5 Administration

| Method | Endpoint | Description | Access |
|---|---|---|---|
| GET | `/api/admin/applications` | Pending artist applications | `ADMIN` |
| PUT | `/api/admin/applications/{id}` | Approve or reject an application | `ADMIN` |
| GET | `/api/admin/content/pending` | Songs awaiting review | `ADMIN` |
| PUT | `/api/admin/content/{id}/review` | Approve or reject a song | `ADMIN` |

### 4.6 Conventions

**Status codes:** `200` OK, `201` Created, `204` No Content, `400` validation error, `401` unauthenticated, `403` forbidden, `404` not found, `409` conflict.

**Error format**

```json
{
  "timestamp": "2026-01-01T00:00:00Z",
  "status": 404,
  "error": "Not Found",
  "message": "Song not found",
  "path": "/api/songs/10"
}
```

**Login example**

```http
POST /api/auth/login
Content-Type: application/json

{ "username": "<username>", "password": "<password>" }
```

```json
{
  "accessToken": "<jwt>",
  "tokenType": "Bearer",
  "expiresIn": 900,
  "user": { "id": 1, "username": "<username>", "role": "USER" }
}
```

---

## 5. Security

### 5.1 Authentication

- Passwords are hashed with **BCrypt**; plain text is never stored.
- Login returns a short-lived **JWT access token** (signed with HMAC-SHA256, 15 minutes) in the response body.
- A longer-lived **refresh token** is delivered in an **HttpOnly cookie**, so JavaScript cannot read it (mitigates token theft via XSS).
- `/api/auth/refresh` reads the cookie and issues a new access token, so the client stays signed in without re-entering credentials.
- Access tokens are validated by a Spring Security filter on each request; the server keeps no HTTP session (stateless).

### 5.2 Authorization

Role-based access control with a role hierarchy:

| Role | Permissions |
|---|---|
| `USER` | Streaming, library, playlists, artist application |
| `ARTIST` | `USER` permissions + albums and song uploads |
| `ADMIN` | Moderation of artist applications and songs |

Rules are enforced on the server for every protected endpoint; the client UI is never trusted to hide actions. Users can only modify their own playlists, favorites, and follows.

### 5.3 Application Hardening

- **Input validation:** Jakarta Validation on request DTOs; unified error responses that do not expose stack traces.
- **Content control:** uploaded songs are not public until an admin approves them; duration is computed server-side.
- **CORS:** an explicit list of allowed origins (never `*` when cookies are used).
- **Secrets:** database credentials, JWT secret, and Cloudinary keys come from environment variables and are never committed to Git.
- **Environment separation:** use different credentials and JWT secrets for development and production.
- **Production exposure:** serve over HTTPS, set the refresh cookie `Secure`, expose only `/actuator/health` publicly, and disable or restrict Swagger UI.

### 5.4 Known Gaps

- Rate limiting on authentication endpoints (brute-force protection) is not implemented yet.

---

## 6. Testing & Deployment

### 6.1 Testing

| Level | What it covers |
|---|---|
| Unit | Use-case business rules, DTO mapping, domain behavior |
| Integration | Repository queries, Flyway migrations, controller endpoints (`@SpringBootTest`, `MockMvc`) |
| Security | Access rules for `USER`, `ARTIST`, `ADMIN`; unauthenticated access |

Main scenarios: registration, login, token refresh, logout; CRUD for songs, albums, playlists; role-based authorization; error response mapping.

```bash
./mvnw test                       # run all tests
./mvnw test -Dtest=<TestClass>    # run one test class
```

Use a separate test database; never run tests against production data.

### 6.2 Local Run

```bash
git clone https://github.com/Minhhau32223/spotify_clone_back.git
cd spotify_clone_back
./mvnw spring-boot:run            # Windows: .\mvnw.cmd spring-boot:run
```

Prerequisites: JDK 17+, PostgreSQL, and the environment variables below. Flyway applies migrations on startup. The server listens on port `8000`.

### 6.3 Configuration (environment variables)

| Variable | Description |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection |
| `JWT_SECRET` | JWT signing key (long random value) |
| `JWT_EXPIRATION`, `JWT_REFRESH_EXPIRATION` | Token lifetimes in milliseconds |
| `CORS_ALLOWED_ORIGINS` | Allowed frontend origins |
| `CLOUDINARY_CLOUD_NAME`, `CLOUDINARY_API_KEY`, `CLOUDINARY_API_SECRET` | Media storage |
| `CACHE_TYPE` | `none` (default) or `redis` |

### 6.4 Docker

```bash
docker compose up -d --build                 # app + PostgreSQL (+ Redis) locally
docker build -t spotify-clone-back:latest .  # production image
```

Pass configuration to the container through environment variables or the platform's secret manager; do not bake secrets into the image.

### 6.5 Deployment Architecture

```
 Clients --HTTPS--> Reverse proxy (Nginx) --> Spring Boot (Docker)
                                                 |             |
                                                 v             v
                                            PostgreSQL     Cloudinary
```

- The API container is stateless and can be replicated behind a load balancer.
- PostgreSQL should be a managed or backed-up instance.
- Health check endpoint: `/actuator/health`.

---

Author: Minh Hậu - [@Minhhau32223](https://github.com/Minhhau32223) · Backend: [spotify_clone_back](https://github.com/Minhhau32223/spotify_clone_back) · Frontend: [music_front](https://github.com/Minhhau32223/music_front)
