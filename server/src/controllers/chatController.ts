import { Response } from "express";
import prisma from "../db";
import { AuthenticatedRequest } from "../middleware/auth";

export async function getConversations(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });

  try {
    const conversations = await prisma.conversation.findMany({
      where: { userId: req.user.id },
      orderBy: [
        { isPinned: "desc" },
        { updatedAt: "desc" }
      ]
    });
    return res.json(conversations);
  } catch (error: any) {
    console.error("Get Conversations Error:", error);
    return res.status(500).json({ error: "Failed to retrieve conversations" });
  }
}

export async function createConversation(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { title, selectedModel } = req.body;

  if (!title) {
    return res.status(400).json({ error: "Title is required" });
  }

  try {
    const conversation = await prisma.conversation.create({
      data: {
        title: title.trim(),
        selectedModel: selectedModel || "gemini-3.5-flash",
        userId: req.user.id
      }
    });
    return res.status(201).json(conversation);
  } catch (error: any) {
    console.error("Create Conversation Error:", error);
    return res.status(500).json({ error: "Failed to create conversation" });
  }
}

export async function updateConversation(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { id } = req.params;
  const { selectedModel, isPinned, title } = req.body;

  try {
    const conversation = await prisma.conversation.findFirst({
      where: { id, userId: req.user.id }
    });

    if (!conversation) {
      return res.status(404).json({ error: "Conversation not found or access denied" });
    }

    const updated = await prisma.conversation.update({
      where: { id },
      data: {
        title: title !== undefined ? title.trim() : undefined,
        selectedModel: selectedModel !== undefined ? selectedModel : undefined,
        isPinned: isPinned !== undefined ? isPinned : undefined
      }
    });

    return res.json(updated);
  } catch (error: any) {
    console.error("Update Conversation Error:", error);
    return res.status(500).json({ error: "Failed to update conversation" });
  }
}

export async function deleteConversation(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { id } = req.params;

  try {
    const conversation = await prisma.conversation.findFirst({
      where: { id, userId: req.user.id }
    });

    if (!conversation) {
      return res.status(404).json({ error: "Conversation not found or access denied" });
    }

    await prisma.conversation.delete({
      where: { id }
    });

    return res.json({ message: "Conversation deleted successfully" });
  } catch (error: any) {
    console.error("Delete Conversation Error:", error);
    return res.status(500).json({ error: "Failed to delete conversation" });
  }
}

export async function getMessages(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { conversationId } = req.params;

  try {
    const conversation = await prisma.conversation.findFirst({
      where: { id: conversationId, userId: req.user.id }
    });

    if (!conversation) {
      return res.status(404).json({ error: "Conversation not found or access denied" });
    }

    const messages = await prisma.message.findMany({
      where: { conversationId },
      orderBy: { timestamp: "asc" }
    });

    return res.json(messages);
  } catch (error: any) {
    console.error("Get Messages Error:", error);
    return res.status(500).json({ error: "Failed to retrieve messages" });
  }
}

export async function createMessage(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { conversationId } = req.params;
  const { content, fileAttachment, voiceAttachment, voiceDuration, replyToId } = req.body;

  if (!content && !fileAttachment && !voiceAttachment) {
    return res.status(400).json({ error: "Message content or attachment is required" });
  }

  try {
    const conversation = await prisma.conversation.findFirst({
      where: { id: conversationId, userId: req.user.id }
    });

    if (!conversation) {
      return res.status(404).json({ error: "Conversation not found or access denied" });
    }

    const message = await prisma.message.create({
      data: {
        conversationId,
        senderId: req.user.id,
        senderName: req.user.name,
        content: content || "",
        fileAttachment,
        voiceAttachment,
        voiceDuration: voiceDuration || 0,
        replyToId,
        isGroup: false
      }
    });

    // Touch conversation updated timestamp
    await prisma.conversation.update({
      where: { id: conversationId },
      data: { updatedAt: new Date() }
    });

    return res.status(201).json(message);
  } catch (error: any) {
    console.error("Create Message Error:", error);
    return res.status(500).json({ error: "Failed to save message" });
  }
}

export async function editMessage(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { messageId } = req.params;
  const { content } = req.body;

  try {
    const msg = await prisma.message.findFirst({
      where: { id: messageId, senderId: req.user.id }
    });

    if (!msg) {
      return res.status(404).json({ error: "Message not found or you are not the sender" });
    }

    const updated = await prisma.message.update({
      where: { id: messageId },
      data: { content }
    });

    return res.json(updated);
  } catch (error: any) {
    console.error("Edit Message Error:", error);
    return res.status(500).json({ error: "Failed to edit message" });
  }
}

export async function deleteMessage(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { messageId } = req.params;

  try {
    const msg = await prisma.message.findFirst({
      where: { id: messageId, senderId: req.user.id }
    });

    if (!msg) {
      return res.status(404).json({ error: "Message not found or access denied" });
    }

    await prisma.message.delete({
      where: { id: messageId }
    });

    return res.json({ message: "Message deleted successfully" });
  } catch (error: any) {
    console.error("Delete Message Error:", error);
    return res.status(500).json({ error: "Failed to delete message" });
  }
}
