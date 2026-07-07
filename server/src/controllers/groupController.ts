import { Response } from "express";
import prisma from "../db";
import { AuthenticatedRequest } from "../middleware/auth";

// --- Groups & Members ---

export async function getGroups(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });

  try {
    const groups = await prisma.group.findMany({
      where: {
        members: {
          some: { userId: req.user.id }
        }
      },
      include: {
        members: {
          include: {
            user: {
              select: { id: true, name: true, email: true, avatarUrl: true }
            }
          }
        }
      },
      orderBy: { createdAt: "desc" }
    });
    return res.json(groups);
  } catch (error: any) {
    console.error("Get Groups Error:", error);
    return res.status(500).json({ error: "Failed to retrieve groups" });
  }
}

export async function createGroup(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { name, description } = req.body;

  if (!name) {
    return res.status(400).json({ error: "Group name is required" });
  }

  try {
    const group = await prisma.group.create({
      data: {
        name: name.trim(),
        description: description || "",
        ownerId: req.user.id,
        members: {
          create: {
            userId: req.user.id,
            role: "Owner"
          }
        }
      },
      include: {
        members: true
      }
    });
    return res.status(201).json(group);
  } catch (error: any) {
    console.error("Create Group Error:", error);
    return res.status(500).json({ error: "Failed to create group" });
  }
}

export async function inviteMember(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { groupId } = req.params;
  const { email, role } = req.body;

  if (!email) {
    return res.status(400).json({ error: "Email is required to invite" });
  }

  try {
    // Check if requester has admin/owner rights in group
    const membership = await prisma.groupMember.findFirst({
      where: { groupId, userId: req.user.id }
    });

    if (!membership || (membership.role !== "Owner" && membership.role !== "Admin")) {
      return res.status(403).json({ error: "You don't have permission to invite members" });
    }

    const invitee = await prisma.user.findUnique({
      where: { email: email.toLowerCase().trim() }
    });

    if (!invitee) {
      return res.status(404).json({ error: "User with this email not registered on Lyra Co-pilot" });
    }

    const existingMember = await prisma.groupMember.findFirst({
      where: { groupId, userId: invitee.id }
    });

    if (existingMember) {
      return res.status(400).json({ error: "User is already a member of this group" });
    }

    const newMember = await prisma.groupMember.create({
      data: {
        groupId,
        userId: invitee.id,
        role: role || "Member"
      },
      include: {
        user: { select: { id: true, name: true, email: true, avatarUrl: true } }
      }
    });

    return res.status(201).json({
      message: "Member added successfully",
      member: newMember
    });
  } catch (error: any) {
    console.error("Invite Member Error:", error);
    return res.status(500).json({ error: "Failed to invite member" });
  }
}

export async function removeMember(req: AuthenticatedRequest, res: Response) {
  if (!req.user) return res.status(401).json({ error: "Unauthorized" });
  const { groupId, memberUserId } = req.params;

  try {
    const requesterMembership = await prisma.groupMember.findFirst({
      where: { groupId, userId: req.user.id }
    });

    if (!requesterMembership || (requesterMembership.role !== "Owner" && requesterMembership.role !== "Admin" && req.user.id !== memberUserId)) {
      return res.status(403).json({ error: "No permission to perform this removal" });
    }

    const targetMembership = await prisma.groupMember.findFirst({
      where: { groupId, userId: memberUserId }
    });

    if (!targetMembership) {
      return res.status(404).json({ error: "Target member not found in group" });
    }

    if (targetMembership.role === "Owner" && req.user.id !== memberUserId) {
      return res.status(403).json({ error: "Cannot remove the group owner" });
    }

    await prisma.groupMember.delete({
      where: { id: targetMembership.id }
    });

    return res.json({ message: "Member removed successfully" });
  } catch (error: any) {
    console.error("Remove Member Error:", error);
    return res.status(500).json({ error: "Failed to remove member" });
  }
}

// --- Shared Group Tasks ---

export async function getTasks(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  try {
    const tasks = await prisma.task.findMany({
      where: { groupId },
      orderBy: { dueDate: "asc" }
    });
    return res.json(tasks);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to retrieve tasks" });
  }
}

export async function createTask(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { title, description, assignedTo, dueDate, milestoneId } = req.body;

  if (!title) return res.status(400).json({ error: "Title is required" });

  try {
    const task = await prisma.task.create({
      data: {
        groupId,
        title,
        description: description || "",
        assignedTo,
        milestoneId,
        dueDate: dueDate ? new Date(dueDate) : null
      }
    });
    return res.status(201).json(task);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to create task" });
  }
}

export async function updateTask(req: AuthenticatedRequest, res: Response) {
  const { taskId } = req.params;
  const { title, description, status, assignedTo, dueDate } = req.body;

  try {
    const updated = await prisma.task.update({
      where: { id: taskId },
      data: {
        title,
        description,
        status,
        assignedTo,
        dueDate: dueDate ? new Date(dueDate) : undefined
      }
    });
    return res.json(updated);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to update task" });
  }
}

export async function deleteTask(req: AuthenticatedRequest, res: Response) {
  const { taskId } = req.params;
  try {
    await prisma.task.delete({ where: { id: taskId } });
    return res.json({ message: "Task deleted" });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to delete task" });
  }
}

// --- Shared Group Milestones ---

export async function getMilestones(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  try {
    const milestones = await prisma.milestone.findMany({
      where: { groupId },
      orderBy: { targetDate: "asc" }
    });
    return res.json(milestones);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to retrieve milestones" });
  }
}

export async function createMilestone(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { title, targetDate } = req.body;

  if (!title || !targetDate) {
    return res.status(400).json({ error: "Title and target date are required" });
  }

  try {
    const milestone = await prisma.milestone.create({
      data: {
        groupId,
        title,
        targetDate: new Date(targetDate)
      }
    });
    return res.status(201).json(milestone);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to create milestone" });
  }
}

export async function updateMilestone(req: AuthenticatedRequest, res: Response) {
  const { milestoneId } = req.params;
  const { title, targetDate, isCompleted } = req.body;

  try {
    const updated = await prisma.milestone.update({
      where: { id: milestoneId },
      data: {
        title,
        targetDate: targetDate ? new Date(targetDate) : undefined,
        isCompleted
      }
    });
    return res.json(updated);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to update milestone" });
  }
}

export async function deleteMilestone(req: AuthenticatedRequest, res: Response) {
  const { milestoneId } = req.params;
  try {
    await prisma.milestone.delete({ where: { id: milestoneId } });
    return res.json({ message: "Milestone deleted" });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to delete milestone" });
  }
}

// --- Shared Documents ---

export async function getDocuments(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  try {
    const docs = await prisma.document.findMany({
      where: { groupId },
      orderBy: { updatedAt: "desc" }
    });
    return res.json(docs);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to retrieve documents" });
  }
}

export async function createDocument(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { title, content } = req.body;

  if (!title) return res.status(400).json({ error: "Title is required" });

  try {
    const doc = await prisma.document.create({
      data: {
        groupId,
        title,
        content: content || ""
      }
    });
    return res.status(201).json(doc);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to create document" });
  }
}

export async function updateDocument(req: AuthenticatedRequest, res: Response) {
  const { documentId } = req.params;
  const { title, content } = req.body;

  try {
    const updated = await prisma.document.update({
      where: { id: documentId },
      data: { title, content }
    });
    return res.json(updated);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to update document" });
  }
}

export async function deleteDocument(req: AuthenticatedRequest, res: Response) {
  const { documentId } = req.params;
  try {
    await prisma.document.delete({ where: { id: documentId } });
    return res.json({ message: "Document deleted" });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to delete document" });
  }
}

// --- Roadmaps ---

export async function getRoadmap(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  try {
    const roadmap = await prisma.roadmapItem.findMany({
      where: { groupId },
      orderBy: { quarter: "asc" }
    });
    return res.json(roadmap);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to retrieve roadmap items" });
  }
}

export async function createRoadmapItem(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { quarter, title, description, status } = req.body;

  if (!quarter || !title) {
    return res.status(400).json({ error: "Quarter and title are required" });
  }

  try {
    const item = await prisma.roadmapItem.create({
      data: {
        groupId,
        quarter,
        title,
        description: description || "",
        status: status || "Planned"
      }
    });
    return res.status(201).json(item);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to create roadmap item" });
  }
}

export async function updateRoadmapItem(req: AuthenticatedRequest, res: Response) {
  const { itemId } = req.params;
  const { quarter, title, description, status } = req.body;

  try {
    const updated = await prisma.roadmapItem.update({
      where: { id: itemId },
      data: { quarter, title, description, status }
    });
    return res.json(updated);
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to update roadmap item" });
  }
}

export async function deleteRoadmapItem(req: AuthenticatedRequest, res: Response) {
  const { itemId } = req.params;
  try {
    await prisma.roadmapItem.delete({ where: { id: itemId } });
    return res.json({ message: "Roadmap item deleted" });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to delete roadmap item" });
  }
}
