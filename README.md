# Keeply

Biblioteca personal para guardar en un solo sitio todo lo que ves, lees o juegas: películas, series, anime, manga, libros, cómics y videojuegos.

Es mi proyecto final (TFG) del ciclo de Desarrollo de Aplicaciones Web en el IES Alixar.

**Demo:** https://proyecto-intermodular-keeply.vercel.app

| Inicio | Biblioteca |
| --- | --- |
| ![Pantalla de inicio de Keeply](docs/home.jpg) | ![Biblioteca de un usuario](docs/biblioteca.jpg) |

## Qué permite hacer

- Buscar obras en TMDB, RAWG, Jikan (MyAnimeList) y Google Books desde un único buscador.
- Añadirlas a tu biblioteca con su estado (pendiente, en progreso, completado, abandonado) y tu valoración.
- Escribir notas en cada obra y adjuntar imágenes, vídeos o audios.
- Ver el perfil y la biblioteca de otros usuarios, y seguirlos.
- Registrarte con usuario y contraseña o con Google.
- Usar la web en español o inglés, con tema claro u oscuro.

## Tecnologías

| Parte | Tecnologías |
| --- | --- |
| Frontend | Angular 19, TypeScript, SCSS, ngx-translate |
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Autenticación | JWT, BCrypt y Google Identity |
| Base de datos | MySQL / MariaDB |
| Despliegue | Vercel (frontend) y Railway (backend) |
| Pruebas | JUnit, MockMvc y H2, con GitHub Actions |

## Seguridad

- Las contraseñas se guardan cifradas con BCrypt y la API nunca devuelve el hash ni el email de otros usuarios.
- Cada usuario solo puede modificar su cuenta, su biblioteca, sus notas y sus seguimientos.
- Los archivos subidos se validan por tipo, extensión y tamaño.
- Las claves se leen de variables de entorno.

Estas reglas de permisos están cubiertas por [tests de integración](keeply-backend/src/test/java/com/proyecto/keeply/PermisosIntegrationTests.java).

## Ejecutarlo en local

Necesitas Java 21, Maven, Node.js 22 y Docker.

**Backend** (http://localhost:8080)

```bash
cd keeply-backend
docker compose up -d
cp .env.example .env      # rellena al menos JWT_SECRET
set -a; source .env; set +a
mvn spring-boot:run
```

Las claves de TMDB, RAWG y Google Books son opcionales. Sin la de TMDB, las búsquedas de películas y series devuelven datos de ejemplo.

**Frontend** (http://localhost:4200)

```bash
cd keeply-frontend
npm ci
npm start
```

**Tests del backend**

```bash
cd keeply-backend
mvn test
```

## Estructura

```
keeply-backend/    API REST (controladores, servicios, entidades y seguridad)
keeply-frontend/   Aplicación Angular
docs/              Capturas
```

## Autor

Álvaro Ortega Benítez · [GitHub](https://github.com/aortben)
