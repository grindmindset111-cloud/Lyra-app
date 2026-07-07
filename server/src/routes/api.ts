import { Router } from "express";
import { authenticateToken } from "../middleware/auth";
import {
  register,
  login,
  resetPassword,
  getProfile,
  updateProfile
} from "../controllers/authController";
import {
  getConversations,
  createConversation,
  updateConversation,
  deleteConversation,
  getMessages,
  createMessage,
  editMessage,
  deleteMessage
} from "../controllers/chatController";
import {
  getGroups,
  createGroup,
  inviteMember,
  removeMember,
  getTasks,
  createTask,
  updateTask,
  deleteTask,
  getMilestones,
  createMilestone,
  updateMilestone,
  deleteMilestone,
  getDocuments,
  createDocument,
  updateDocument,
  deleteDocument,
  getRoadmap,
  createRoadmapItem,
  updateRoadmapItem,
  deleteRoadmapItem
} from "../controllers/groupController";
import {
  getAiMemory,
  updateAiMemory,
  queryGroupAi
} from "../controllers/aiController";

const router = Router();

// --- Authentication & User profiles ---
router.post("/auth/register", register as any);
router.post("/auth/login", login as any);
router.post("/auth/reset-password", resetPassword as any);
router.get("/auth/profile", authenticateToken as any, getProfile as any);
router.put("/auth/profile", authenticateToken as any, updateProfile as any);

// --- Private Conversations ---
router.get("/conversations", authenticateToken as any, getConversations as any);
router.post("/conversations", authenticateToken as any, createConversation as any);
router.put("/conversations/:id", authenticateToken as any, updateConversation as any);
router.delete("/conversations/:id", authenticateToken as any, deleteConversation as any);

// --- Messages inside Private Conversations ---
router.get("/conversations/:conversationId/messages", authenticateToken as any, getMessages as any);
router.post("/conversations/:conversationId/messages", authenticateToken as any, createMessage as any);
router.put("/messages/:messageId", authenticateToken as any, editMessage as any);
router.delete("/messages/:messageId", authenticateToken as any, deleteMessage as any);

// --- Collaborative Groups ---
router.get("/groups", authenticateToken as any, getGroups as any);
router.post("/groups", authenticateToken as any, createGroup as any);
router.post("/groups/:groupId/invite", authenticateToken as any, inviteMember as any);
router.delete("/groups/:groupId/members/:memberUserId", authenticateToken as any, removeMember as any);

// --- Group Workspaces (Tasks, Documents, Milestones, Roadmaps) ---
router.get("/groups/:groupId/tasks", authenticateToken as any, getTasks as any);
router.post("/groups/:groupId/tasks", authenticateToken as any, createTask as any);
router.put("/tasks/:taskId", authenticateToken as any, updateTask as any);
router.delete("/tasks/:taskId", authenticateToken as any, deleteTask as any);

router.get("/groups/:groupId/milestones", authenticateToken as any, getMilestones as any);
router.post("/groups/:groupId/milestones", authenticateToken as any, createMilestone as any);
router.put("/milestones/:milestoneId", authenticateToken as any, updateMilestone as any);
router.delete("/milestones/:milestoneId", authenticateToken as any, deleteMilestone as any);

router.get("/groups/:groupId/documents", authenticateToken as any, getDocuments as any);
router.post("/groups/:groupId/documents", authenticateToken as any, createDocument as any);
router.put("/documents/:documentId", authenticateToken as any, updateDocument as any);
router.delete("/documents/:documentId", authenticateToken as any, deleteDocument as any);

router.get("/groups/:groupId/roadmap", authenticateToken as any, getRoadmap as any);
router.post("/groups/:groupId/roadmap", authenticateToken as any, createRoadmapItem as any);
router.put("/roadmap/:itemId", authenticateToken as any, updateRoadmapItem as any);
router.delete("/roadmap/:itemId", authenticateToken as any, deleteRoadmapItem as any);

// --- AI Collective Memory & Interaction ---
router.get("/groups/:groupId/ai-memory", authenticateToken as any, getAiMemory as any);
router.put("/groups/:groupId/ai-memory", authenticateToken as any, updateAiMemory as any);
router.post("/groups/:groupId/query-ai", authenticateToken as any, queryGroupAi as any);

export default router;
