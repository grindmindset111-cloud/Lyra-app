# Lyra Co-pilot Collaborative Backend

A complete production-ready, client-server collaborative workspace server for **Lyra Co-pilot**.

Built using:
- **Node.js** & **TypeScript**
- **Express** (REST API)
- **PostgreSQL** & **Prisma ORM**
- **Socket.IO** (Real-time group collaboration & messaging WebSockets)
- **JWT Cryptography** (Secure user authentication)
- **Docker & Docker Compose** (Containerized orchestration)

---

## 🛠️ Folder Structure Overview

```text
/server
├── prisma/
│   └── schema.prisma        # Database entity declarations (PostgreSQL-mapped)
├── src/
│   ├── controllers/
│   │   ├── aiController.ts  # Workspace AI and collective group context queries
│   │   ├── authController.ts# User register, login, profile, and resets
│   │   ├── chatController.ts# Private chat and remote message synchronization
│   │   └── groupController.ts# Shared project task management, doc edits, roadmaps
│   ├── middleware/
│   │   └── auth.ts          # Bearer Token cryptography verifier
│   ├── db.ts                # PrismaClient instance exports
│   ├── server.ts            # Entry point for HTTP Server, Express, & WebSockets
│   └── routes/
│       └── api.ts           # Unified API router mounting endpoints
├── Dockerfile               # Multi-stage release container setup
├── docker-compose.yml       # PostgreSQL database + Express backend orchestration
├── package.json             # NPM project definitions
└── tsconfig.json            # TypeScript build preferences
```

---

## 🔑 Environment Configuration

Create a `.env` file in the `/server` directory:

```env
PORT=3000
DATABASE_URL="postgresql://postgres:lyra_secure_password_2026@localhost:5432/lyra_db?schema=public"
JWT_SECRET="lyra_production_signing_key_987654321"
GEMINI_API_KEY="YOUR_GOOGLE_AI_STUDIO_KEY"
```

---

## 🚀 Deployment Instructions

### Method A: Docker Compose (Recommended)

To launch the backend along with a pre-configured PostgreSQL database in one single step:

```bash
# 1. Start both database and api-backend containers in detached mode
docker-compose up -d

# 2. Run Prisma migrations inside the backend container to provision PostgreSQL tables
docker-compose exec backend npx prisma migrate dev --name init
```

### Method B: Manual NPM Build

If you are hosting your own PostgreSQL server or want to run it directly:

```bash
# 1. Install all production and development dependencies
npm install

# 2. Generate the local Prisma Client schemas
npx prisma generate

# 3. Apply migrations to your PostgreSQL target
npx prisma migrate dev --name init

# 4. Build TypeScript source files to distribution target
npm run build

# 5. Launch the compiled production server
npm start

# (Alternatively, run the livereload dev server)
npm run dev
```

---

## 📡 REST API Route Specifications

| Endpoint | Method | Security | Description |
| :--- | :--- | :--- | :--- |
| **`POST /api/auth/register`** | POST | Public | Standard signup. Returns JWT & User profiles |
| **`POST /api/auth/login`** | POST | Public | Standard signin. Returns JWT & User profiles |
| **`POST /api/auth/reset-password`** | POST | Public | Changes password for provided email account |
| **`GET /api/auth/profile`** | GET | JWT Auth | Returns authenticated user metadata |
| **`PUT /api/auth/profile`** | PUT | JWT Auth | Updates user profile details |
| **`GET /api/conversations`** | GET | JWT Auth | Returns all active synchronized private chats |
| **`POST /api/conversations`** | POST | JWT Auth | Opens a new synchronized private conversation |
| **`GET /api/conversations/:id/messages`** | GET | JWT Auth | Downloads synchronized message history |
| **`GET /api/groups`** | GET | JWT Auth | Fetches workspaces current user is a member of |
| **`POST /api/groups`** | POST | JWT Auth | Provisions a new collaborative team workspace |
| **`POST /api/groups/:id/invite`** | POST | JWT Auth | Invites and validates a team member to join |
| **`GET /api/groups/:id/tasks`** | GET | JWT Auth | Fetches the shared kanban tasks for a group |
| **`GET /api/groups/:id/documents`** | GET | JWT Auth | Synchronizes team documents and wikis |
| **`GET /api/groups/:id/roadmap`** | GET | JWT Auth | Pulls the collaborative quarterly roadmap timeline |
| **`POST /api/groups/:id/query-ai`** | POST | JWT Auth | Direct collaborative AI workspace context processing |

---

## 🔌 WebSocket Events (Socket.IO)

Clients connect to the server with `io("http://<your-ip>:3000", { auth: { token: "JWT_TOKEN" } })`.

### Client to Server (Emitters)
- **`join_group` (groupId)**: Subscribes socket to updates in collaborative space room `group_<groupId>`.
- **`leave_group` (groupId)**: Unsubscribes from group updates.
- **`typing` ({ groupId?, conversationId?, isTyping })**: Notifies workspace that user is actively typing.
- **`send_message` ({ groupId?, conversationId?, content, fileAttachment?, voiceAttachment?, voiceDuration? })**: Emits and persists a chat message in real time.
- **`update_workspace_item` ({ groupId, itemType, action, item })**: Signals real-time structural data changes (e.g. task status edits, roadmap additions, document saving).

### Server to Client (Listeners)
- **`member_joined`**: Notifies room when a collaborator enters active status.
- **`member_left`**: Notifies when a collaborator closes space session.
- **`user_typing`**: Triggers real-time "typing..." bubble on active client views.
- **`new_message`**: Dispatches newly saved messages instantly.
- **`workspace_item_changed`**: Broadcasts structural collaborative updates to keep screens in perfect sync.
