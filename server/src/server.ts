import express from "express";
import http from "http";
import { Server, Socket } from "socket.io";
import cors from "cors";
import dotenv from "dotenv";
import jwt from "jsonwebtoken";
import apiRoutes from "./routes/api";
import prisma from "./db";

dotenv.config();

const app = express();
const server = http.createServer(app);

// Enable cross-origin resource sharing
app.use(cors({ origin: "*" }));
app.use(express.json());

// Serve static directory for optional file uploads / cloud storage simulations
app.use("/uploads", express.static("uploads"));

// REST APIs mount
app.use("/api", apiRoutes);

app.get("/", (req, res) => {
  res.json({
    status: "online",
    name: "Lyra Workspace Co-pilot API Server",
    version: "1.0.0",
    docs: "/api"
  });
});

// Configure Socket.IO
const io = new Server(server, {
  cors: {
    origin: "*",
    methods: ["GET", "POST"]
  }
});

const JWT_SECRET = process.env.JWT_SECRET || "lyra_production_signing_key_987654321";

// Authenticate Socket connections
io.use((socket: Socket, next) => {
  const token = socket.handshake.auth?.token || socket.handshake.headers?.authorization?.split(" ")[1];

  if (!token) {
    return next(new Error("Authentication error: Token is missing"));
  }

  try {
    const decoded = jwt.verify(token, JWT_SECRET) as {
      id: string;
      email: string;
      name: string;
    };
    (socket as any).user = decoded;
    next();
  } catch (err) {
    return next(new Error("Authentication error: Invalid or expired token"));
  }
});

// Real-time collaborative connection events
io.on("connection", (socket: Socket) => {
  const user = (socket as any).user;
  console.log(`📡 Socket connected: ${user.name} (${user.email}) - id: ${socket.id}`);

  // User joins their own notification room
  socket.join(`user_${user.id}`);

  // User joins a group collaborative room
  socket.on("join_group", (groupId: string) => {
    socket.join(`group_${groupId}`);
    console.log(`👥 User ${user.name} joined workspace room: group_${groupId}`);
    socket.to(`group_${groupId}`).emit("member_joined", {
      userId: user.id,
      name: user.name,
      timestamp: Date.now()
    });
  });

  // User leaves a group room
  socket.on("leave_group", (groupId: string) => {
    socket.leave(`group_${groupId}`);
    console.log(`👥 User ${user.name} left workspace room: group_${groupId}`);
    socket.to(`group_${groupId}`).emit("member_left", {
      userId: user.id,
      name: user.name
    });
  });

  // Broadcast typed status
  socket.on("typing", (data: { groupId?: string; conversationId?: string; isTyping: boolean }) => {
    const payload = {
      userId: user.id,
      name: user.name,
      isTyping: data.isTyping
    };
    if (data.groupId) {
      socket.to(`group_${data.groupId}`).emit("user_typing", payload);
    } else if (data.conversationId) {
      // Find the counterparty user ID for the private conversation
      prisma.conversation.findUnique({
        where: { id: data.conversationId },
        select: { userId: true }
      }).then(conv => {
        if (conv) {
          socket.to(`user_${conv.userId}`).emit("user_typing", {
            ...payload,
            conversationId: data.conversationId
          });
        }
      });
    }
  });

  // Socket action for real-time collaborative message transmission
  socket.on("send_message", async (msgData: {
    groupId?: string;
    conversationId?: string;
    content: string;
    fileAttachment?: string;
    voiceAttachment?: string;
    voiceDuration?: number;
    replyToId?: string;
  }) => {
    try {
      const isGroup = !!msgData.groupId;
      const dbMessage = await prisma.message.create({
        data: {
          groupId: msgData.groupId || null,
          conversationId: msgData.conversationId || null,
          senderId: user.id,
          senderName: user.name,
          senderAvatar: null,
          content: msgData.content,
          fileAttachment: msgData.fileAttachment || null,
          voiceAttachment: msgData.voiceAttachment || null,
          voiceDuration: msgData.voiceDuration || 0,
          replyToId: msgData.replyToId || null,
          isGroup
        }
      });

      // Broadcast message event
      if (isGroup) {
        io.to(`group_${msgData.groupId}`).emit("new_message", dbMessage);
      } else if (msgData.conversationId) {
        // Find owner of private conversation to emit to them too
        const conv = await prisma.conversation.findUnique({
          where: { id: msgData.conversationId },
          select: { userId: true }
        });
        if (conv) {
          io.to(`user_${conv.userId}`).to(`user_${user.id}`).emit("new_message", dbMessage);
        }
      }
    } catch (err) {
      console.error("Socket send_message error:", err);
      socket.emit("error_message", { error: "Failed to persist and send message" });
    }
  });

  // Real-time group collaborative board synchronization (tasks, doc, roadmap edits)
  socket.on("update_workspace_item", (data: { groupId: string; itemType: "task" | "document" | "roadmap" | "milestone"; action: "create" | "update" | "delete"; item: any }) => {
    socket.to(`group_${data.groupId}`).emit("workspace_item_changed", {
      itemType: data.itemType,
      action: data.action,
      item: data.item,
      byUser: user.name
    });
  });

  socket.on("disconnect", () => {
    console.log(`🔌 Socket disconnected: ${user.name}`);
  });
});

// Create folder for mock uploads if it doesn't exist
import fs from "fs";
if (!fs.existsSync("./uploads")) {
  fs.mkdirSync("./uploads");
}

const PORT = process.env.PORT || 3000;
server.listen(PORT, () => {
  console.log(`🚀 Lyra Backend Running on port ${PORT}`);
});
