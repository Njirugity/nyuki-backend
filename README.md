# nyuki-backend

REST API for **Nyuki**, a personal productivity app. Users set **goals**, break them into **strategies** and **tasks**, put tasks on a **schedule**, track time with **focus sessions**, and keep **to-do lists** of checklist items. A **dashboard** endpoint gives a summary of all of it.

## Tech stack

- Java 21
- Spring Boot
- PostgreSQL
- JWT authentication
- MapStruct and Lombok
- Maven

## Domain model

- A **Goal** is the main container to hold strategies and tasks
- A **Task** can belong to a goal, a strategy, or neither.
- A **Strategy** must belong to a goal.
- A **ToDoList** can be linked to a task or stand on its own.
- Deleting a parent deletes its children (`ON DELETE CASCADE`).
- Every record is owned by a user, and users can only see and change their own data.

Shared enums:

| Enum             | Values                                                   |
|------------------|----------------------------------------------------------|
| `ProgressStatus` | `NOT_STARTED`, `ACTIVE`, `PAUSED`, `COMPLETED`, `CANCELLED` |
| `Priority`       | `LOW`, `MEDIUM`, `HIGH`                                  |

All entities record `createdAt`, `updatedAt`, `createdBy` and `updatedBy` through JPA auditing.

## Getting started

### Prerequisites

- JDK 21
- PostgreSQL running locally

### 1. Create the database

```sql
CREATE DATABASE nyukidb;
CREATE USER briandev WITH PASSWORD 'nyuki';
GRANT ALL PRIVILEGES ON DATABASE nyukidb TO briandev;
```

Or point the app at your own database (see [Configuration](#configuration)).

### 2. Run the app

```bash
./mvnw spring-boot:run
```

The API starts on `http://localhost:8080`.

### 3. Run the tests

```bash
./mvnw test
```

## Configuration

Settings live in `src/main/resources/application.properties`:

| Property                        | Default                                      | Description                          |
|---------------------------------|----------------------------------------------|--------------------------------------|
| `spring.datasource.url`         | `jdbc:postgresql://localhost:5432/nyukidb`   | Database URL                         |
| `spring.datasource.username`    | `briandev`                                   | Database user                        |
| `spring.datasource.password`    | `nyuki`                                      | Database password                    |
| `spring.jpa.hibernate.ddl-auto` | `update`                                | Schema strategy                      |
| `jwt.secret`                    | —                                            | Base64-encoded HMAC key for signing tokens |
| `jwt.expiration`                | `3600000`                                    | Token lifetime in ms (1 hour)        |

Spring Boot lets you override any of these with environment variables, for example:

```bash
SPRING_DATASOURCE_PASSWORD=secret JWT_SECRET=$(openssl rand -base64 32) ./mvnw spring-boot:run
```


## Authentication

Everything except `/api/v1/auth/**` needs a JWT.

**Register**

```bash
curl -X POST http://localhost:8080/api/v1/auth/register \
  -H "Content-Type: application/json" \
  -d '{"userName":"jane","email":"jane@example.com","password":"password123"}'
```

**Log in**

```bash
curl -X POST http://localhost:8080/api/v1/auth/login \
  -H "Content-Type: application/json" \
  -d '{"email":"jane@example.com","password":"password123"}'
```

Both return:

```json
{ "token": "<jwt>", "user": { ... } }
```

Send the token on every other request:

```
Authorization: Bearer <jwt>
```

Requests without a valid token get `401 Unauthorized`.

## API reference

All endpoints are under `/api/v1`. `{id}` values are UUIDs.

### Auth

| Method | Path              | Description          |
|--------|-------------------|----------------------|
| POST   | `/auth/register`  | Create an account    |
| POST   | `/auth/login`     | Get a JWT            |

### Goals

| Method | Path           | Description                |
|--------|----------------|----------------------------|
| POST   | `/goals`       | Create a goal              |
| GET    | `/goals`       | List goals (`search`)      |
| GET    | `/goals/{id}`  | Get a goal                 |
| PATCH  | `/goals/{id}`  | Update a goal              |
| DELETE | `/goals/{id}`  | Delete a goal              |

Required on create: `title`, `priority`. Optional: `description`, `startDate`, `endDate`, `status`.

### Strategies

| Method | Path                | Description                         |
|--------|---------------------|-------------------------------------|
| POST   | `/strategies`       | Create a strategy                   |
| GET    | `/strategies`       | List strategies (`search`, `goalId`) |
| GET    | `/strategies/{id}`  | Get a strategy                      |
| PATCH  | `/strategies/{id}`  | Update a strategy                   |
| DELETE | `/strategies/{id}`  | Delete a strategy                   |

Required on create: `title`, `goalId`. Optional: `description`.

### Tasks

| Method | Path           | Description                                              |
|--------|----------------|----------------------------------------------------------|
| POST   | `/tasks`       | Create a task                                            |
| GET    | `/tasks`       | List tasks (`search`, `goalId`, `strategyId`, `status`)  |
| GET    | `/tasks/{id}`  | Get a task                                               |
| PATCH  | `/tasks/{id}`  | Update a task                                            |
| DELETE | `/tasks/{id}`  | Delete a task                                            |

Required on create: `title`, `priority`. Optional: `description`, `startDate`, `dueDate`, `status`, `goalId`, `strategyId`.

### Schedule

| Method | Path                  | Description                     |
|--------|-----------------------|---------------------------------|
| POST   | `/schedule/{taskId}`  | Schedule a block for a task     |
| GET    | `/schedule`           | List schedule blocks (`taskId`) |
| GET    | `/schedule/{id}`      | Get a schedule block            |
| PATCH  | `/schedule/{id}`      | Update a schedule block         |
| DELETE | `/schedule/{id}`      | Delete a schedule block         |

Body fields: `startDateTime`, `endDateTime`, `notes`.

### Focus sessions

| Method | Path                           | Description                                         |
|--------|--------------------------------|-----------------------------------------------------|
| POST   | `/focus-sessions`              | Start a session                                     |
| GET    | `/focus-sessions`              | List sessions (`scheduleId`, `taskId`, `status`)    |
| GET    | `/focus-sessions/{id}`         | Get a session                                       |
| PATCH  | `/focus-sessions/{id}`         | Update a session                                    |
| POST   | `/focus-sessions/{id}/pause`   | Pause a session                                     |
| POST   | `/focus-sessions/{id}/resume`  | Resume a paused session                             |
| POST   | `/focus-sessions/{id}/stop`    | Stop a session and record its duration              |
| DELETE | `/focus-sessions/{id}`         | Delete a session                                    |

Required on create: `scheduleId`. Optional: `startedAt`, `endedAt`. Time spent paused is not counted in the session's `duration`.

### To-do lists

| Method | Path                | Description                         |
|--------|---------------------|-------------------------------------|
| POST   | `/todo-lists`       | Create a list                       |
| GET    | `/todo-lists`       | List lists (`search`, `taskId`)     |
| GET    | `/todo-lists/{id}`  | Get a list                          |
| PATCH  | `/todo-lists/{id}`  | Update a list                       |
| DELETE | `/todo-lists/{id}`  | Delete a list and its items         |

Required on create: `title`. Optional: `taskId`.

### To-do items

| Method | Path                                | Description                     |
|--------|-------------------------------------|---------------------------------|
| POST   | `/todo-lists/{listId}/items`        | Add an item                     |
| GET    | `/todo-lists/{listId}/items`        | List items (`completed`)        |
| GET    | `/todo-lists/{listId}/items/{id}`   | Get an item                     |
| PATCH  | `/todo-lists/{listId}/items/{id}`   | Update an item                  |
| DELETE | `/todo-lists/{listId}/items/{id}`   | Delete an item                  |

Required on create: `description`. Optional: `completed`.

### Dashboard

| Method | Path          | Description                                                                 |
|--------|---------------|-----------------------------------------------------------------------------|
| GET    | `/dashboard`  | Active and overdue tasks, goal and task counts, and upcoming schedule blocks |

### Pagination

List endpoints are paginated with Spring's standard parameters: `page` (0-based), `size` (default 20) and `sort` (e.g. `sort=createdAt,desc`).

```bash
curl "http://localhost:8080/api/v1/tasks?status=ACTIVE&page=0&size=10" \
  -H "Authorization: Bearer <jwt>"
```

Dates are ISO-8601 instants, e.g. `2026-10-08T09:00:00Z`.

## Project structure

The code is organised by feature. Each feature package has the same layers

