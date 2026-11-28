# demo-jwt-access-refresh — Spring Security + JWT com access e refresh token

API REST com login, usuários e roles salvos no banco H2.

- **Access token**: JWT assinado com chave secreta (HS256), dura 15 min e vai no corpo da resposta. O cliente envia em `Authorization: Bearer <token>`.
- **Refresh token**: texto aleatório (UUID) salvo na tabela `sessions`, dura 7 dias e vai num cookie `HttpOnly`, `Secure`, `SameSite=Strict` com `Path=/auth`.

## Requisitos

- Java 21+
- Maven 3.9+

## Rodar

```bash
mvn spring-boot:run   # aplicação em http://localhost:8080
mvn test              # testes do fluxo completo (AuthFlowTest)
```

## Usuários de teste

Criados ao iniciar (`DemoJwtApplication.initData`):

| Usuário | Senha | Roles |
| --- | --- | --- |
| admin | 123 | ADMIN, USER |
| maria | 123 | USER |

## Endpoints

| Método | Caminho | Acesso | O que faz |
| --- | --- | --- | --- |
| POST | `/auth/login` | público | `{username, password}` → access token no corpo e refresh token no cookie |
| POST | `/auth/refresh` | público (precisa do cookie) | novo access token; 401 se o refresh token for inválido ou estiver expirado |
| POST | `/auth/logout` | público (precisa do cookie) | apaga a sessão do banco e o cookie; 204 |
| GET | `/me` | logado | dados do usuário logado |
| GET | `/users` | ADMIN | lista os usuários |
| POST | `/users` | ADMIN | `{username, password, roles}` → cria um usuário; 201 |

### Requisições com corpo JSON

Só duas requisições têm corpo. Envie sempre o cabeçalho `Content-Type: application/json`.

**`POST /auth/login`**

```json
{
  "username": "maria",
  "password": "123"
}
```

Resposta (200). O `expiresIn` é dado em segundos. O refresh token não aparece no corpo: ele vem no cabeçalho `Set-Cookie`.

```json
{
  "accessToken": "eyJraWQiOi...",
  "expiresIn": 900
}
```

**`POST /users`** (cabeçalho `Authorization: Bearer <access token de um ADMIN>`)

```json
{
  "username": "joao",
  "password": "123",
  "roles": ["USER"]
}
```

`roles` aceita `"ADMIN"`, `"USER"` ou as duas: `["ADMIN", "USER"]`. Resposta (201), sem a senha:

```json
{
  "id": 3,
  "username": "joao",
  "roles": ["USER"]
}
```

`/auth/refresh` e `/auth/logout` não têm corpo: usam o cookie do refresh token. `/me` e `GET /users` também não têm corpo: usam o cabeçalho `Authorization: Bearer <access token>`.

Códigos de resposta: **401** quando falta autenticação ou ela é inválida (sem token, token expirado, refresh token expirado). **403** quando o usuário está autenticado mas não tem a role exigida.

## Testar com curl

O `-c`/`-b cookies.txt` faz o curl guardar e reenviar o cookie, como um navegador faz.

```bash
# 1. Login: guarde o access token e veja o Set-Cookie do refresh token
curl -i -c cookies.txt -X POST localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"maria","password":"123"}'

TOKEN=<cole aqui o accessToken>

# 2. Com access token: 200
curl localhost:8080/me -H "Authorization: Bearer $TOKEN"

# 3. maria não é ADMIN: 403
curl -i localhost:8080/users -H "Authorization: Bearer $TOKEN"

# 4. Novo access token usando o refresh token do cookie
curl -b cookies.txt -X POST localhost:8080/auth/refresh

# 5. Logout: apaga a sessão e o cookie
curl -i -b cookies.txt -c cookies.txt -X POST localhost:8080/auth/logout

# 6. Refresh depois do logout: 401
curl -i -b cookies.txt -X POST localhost:8080/auth/refresh

# 7. Login como admin e criar usuário
curl -X POST localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"username":"admin","password":"123"}'

TOKEN_ADMIN=<cole aqui o accessToken do admin>

curl -X POST localhost:8080/users -H "Authorization: Bearer $TOKEN_ADMIN" \
  -H 'Content-Type: application/json' \
  -d '{"username":"joao","password":"123","roles":["USER"]}'
```

Para ver o conteúdo de um access token, cole-o em [jwt.io](https://jwt.io).

## Console do H2

Abra http://localhost:8080/h2-console com JDBC URL `jdbc:h2:mem:demojwt`, usuário `sa` e senha vazia.

```sql
SELECT * FROM users;
SELECT * FROM roles;
SELECT * FROM users_roles;
SELECT * FROM sessions;   -- uma linha por login; o logout apaga a linha
```

## Job agendado: limpeza de sessões

Quem faz login e nunca mais volta (não faz refresh nem logout) deixa uma linha em `sessions` com o refresh token já expirado. O `job/SessionCleanupJob` apaga essas linhas de tempos em tempos, sem depender de nenhuma requisição HTTP: o próprio Spring chama o método no horário da cron.

O job precisa de três peças:

1. `@EnableScheduling` na `DemoJwtApplication`, que liga o agendador do Spring;
2. a classe do job anotada com `@Component`, para virar um bean;
3. o método anotado com `@Scheduled(cron = "${jwt.refresh-token.cleanup-cron}")`. A cron é lida do `application.properties`.

A cron do Spring tem **6 campos**: `segundo minuto hora dia mês dia-da-semana`.

| Cron | Quando roda |
| --- | --- |
| `0 0 3 * * *` | todo dia às 03:00 (padrão do projeto) |
| `0 * * * * *` | a cada minuto |
| `*/10 * * * * *` | a cada 10 segundos |
| `0 0 * * * MON-FRI` | de hora em hora, de segunda a sexta |

Para ver o job em aula, coloque `jwt.refresh-token.cleanup-cron=*/10 * * * * *` e acompanhe o log:

```text
INFO ... SessionCleanupJob : Limpeza de sessoes: 0 sessao(oes) expirada(s) apagada(s)
```

Para ver uma sessão sendo apagada, faça login e, no console do H2, faça o refresh token expirar:

```sql
UPDATE sessions SET expires_at = DATEADD('DAY', -1, CURRENT_TIMESTAMP);
```

Na próxima execução, o log mostra `1 sessao(oes) expirada(s) apagada(s)` e a linha some da tabela.

## Configurações (`application.properties`)

| Propriedade | Padrão | Para quê |
| --- | --- | --- |
| `jwt.secret` | texto de exemplo | chave do HS256 (mínimo 32 caracteres) |
| `jwt.access-token.expiration` | `15m` | duração do access token |
| `jwt.refresh-token.expiration` | `7d` | duração do refresh token e do cookie |
| `jwt.refresh-token.cookie-secure` | `true` | cookie só em HTTPS (navegadores e curl abrem exceção para `localhost`) |
| `jwt.refresh-token.cleanup-cron` | `0 0 3 * * *` | quando o job apaga as sessões expiradas (todo dia às 03:00) |
| `spring.security.oauth2.resourceserver.jwt.authorities-claim-name` | `roles` | claim do JWT de onde saem as roles |
| `spring.security.oauth2.resourceserver.jwt.authority-prefix` | `ROLE_` | `ADMIN` vira `ROLE_ADMIN`, que é o que `hasRole("ADMIN")` confere |

## Estrutura

```text
src/main/java/com/exemplo/demojwt/
├── DemoJwtApplication.java     # main + dados iniciais
├── config/SecurityConfig.java  # TODA a segurança: regras de URL, senha, login, JWT
├── controller/
│   ├── AuthController.java     # /auth/login, /auth/refresh, /auth/logout
│   └── UserController.java     # /me, /users
├── service/
│   ├── UserService.java        # loadUserByUsername (usado no login), criar e listar usuários
│   └── TokenService.java       # cria access token, sessão (refresh token) e cookie
├── job/
│   └── SessionCleanupJob.java  # tarefa agendada (cron) que apaga as sessões expiradas
├── entity/                     # User, Role, Session (users_roles é @ManyToMany em User)
├── repository/                 # UserRepository, RoleRepository, SessionRepository
└── dto/                        # LoginRequest, TokenResponse, UserRequest, UserResponse
```

## Simplificações deste exemplo

- O logout não invalida o access token já emitido: ele continua valendo até expirar (no máximo 15 min). Por isso a duração é curta.
- O refresh token é salvo puro no banco. Em produção, salve apenas o hash dele (como se faz com senha).
- O refresh token não muda a cada `/auth/refresh` (sem rotação). Ele vale os 7 dias inteiros.
- Sem CORS. Se um front-end em outra origem (ex.: `localhost:5173`) for consumir a API, configure CORS com `allowCredentials(true)`.
