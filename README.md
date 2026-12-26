# Recall · Event photo API

I built Recall so everyone at an event can contribute photos to one album. This repository contains the **Java 21 and Spring Boot** API. I also built the [React Native and Expo app](https://github.com/Austyne/events-photo-mobileapp-frontend).

The mobile app sends image files directly to Supabase Storage. The API stores each image URL, its uploader and its event through Spring Data JPA. This keeps the photo bytes out of the relational database and lets the app retrieve an album with its event details.

## Photo upload contract

```mermaid
sequenceDiagram
    participant App as Mobile app
    participant Storage as Supabase Storage
    participant API as Spring Boot API
    participant DB as Relational database
    App->>Storage: Upload JPEG
    Storage-->>App: Confirm upload
    App->>API: Send event name and image URL with bearer token
    API->>DB: Save picture with event and uploader
    App->>API: Request events
    API->>DB: Read events and picture metadata
    DB-->>API: Event records
    API-->>App: Events with image URLs
```

This diagram shows the requests the API expects. The storage upload and the metadata update are separate writes. An upload can succeed before the API receives the photo URL. To check the entire flow, reload the event and confirm that the picture is present in its `pictures` collection.

## Local development

Use JDK 21 and Maven. The Maven project lives in `recall/`. Run from the repository root with the **local** profile to use a temporary H2 database. The production profile targets PostgreSQL.

```bash
mvn -f recall/pom.xml spring-boot:run -Dspring-boot.run.profiles=local
```

Open [Swagger UI](http://localhost:8080/swagger-ui/index.html) or the [OpenAPI document](http://localhost:8080/v3/api-docs). The local H2 database resets when the process stops. Use test data for the walkthrough.

The local profile generates a fresh JWT signing key on startup. Sign in again after restarting the API.

## Production settings

Set the following environment variables on the API host. The production profile uses PostgreSQL. Docker Compose passes these variables to the API container. For a local Compose launch, copy [.env.example](.env.example) to `.env` and fill it in locally.

| Variable | Value |
| --- | --- |
| `SPRING_DATASOURCE_URL` | PostgreSQL JDBC URL, starting with `jdbc:postgresql://` |
| `SPRING_DATASOURCE_USERNAME` | Database user |
| `SPRING_DATASOURCE_PASSWORD` | Database password |
| `JWT_SECRET_KEY` | A private signing key, for example the output of `openssl rand -hex 32` |

Keep these values on the server. Changing the signing key requires users to sign in again.

## Try the API

1. Register with `POST /users/signup`. Supply `username`, `firstName`, `lastName`, `email` and a test `password`.
2. Call `POST /users/login` with the username and password. In Swagger UI, paste the returned `token` into **Authorize**.
3. Create an event with `POST /events`. Choose a future date. The API takes the host name from the signed-in user.

   ```json
   {
     "name": "Saturday football",
     "date": "2030-09-14",
     "startTime": "14:00:00",
     "endTime": "16:00:00",
     "location": "Leuven"
   }
   ```

4. Send `POST /events/{event}/add-picture` with the event name and a JSON body containing the `url` of a test image. For example, use `{"url":"https://example.com/team.jpg"}` to test the metadata alone.
5. Call `GET /events` and look for the new URL and uploader. Use a URL you control if you want to display the image in the app.

## Code guide

| Area | Behaviour |
| --- | --- |
| [Accounts](recall/src/main/java/com/example/service/UserService.java) | Checks for duplicate usernames, encodes passwords and issues a JWT on login. |
| [Events](recall/src/main/java/com/example/service/EventService.java) | Adds the host as the first participant, uses the authenticated account for membership and checks ownership before deletion. |
| [Pictures](recall/src/main/java/com/example/service/PictureService.java) | Looks up photo records and checks the uploader before deleting a record. |
| [Persistence](recall/src/main/java/com/example/models/Event.java) | Maps the event, participant usernames and associated pictures with JPA. |
| [Mobile upload](https://github.com/Austyne/events-photo-mobileapp-frontend/blob/main/app/camera-test.tsx) | Uploads a JPEG and posts its URL to the API. |

Deleting a picture record removes the database entry. Removing the underlying object from storage is a separate operation.

## Tests

```bash
mvn -f recall/pom.xml -Dspring.profiles.active=local test
```

See the [event tests](recall/src/test/java/com/example/Event/EventTest.java) for date, time and host validation and the [user tests](recall/src/test/java/com/example/User/UserTest.java) for account validation.
