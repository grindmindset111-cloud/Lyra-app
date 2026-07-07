import { Response } from "express";
import prisma from "../db";
import { AuthenticatedRequest } from "../middleware/auth";

const GEMINI_API_KEY = process.env.GEMINI_API_KEY || "";

export async function getAiMemory(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;

  try {
    const group = await prisma.group.findUnique({
      where: { id: groupId },
      select: { aiMemory: true }
    });

    if (!group) return res.status(404).json({ error: "Group not found" });

    return res.json({ aiMemory: group.aiMemory });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to retrieve group AI memory" });
  }
}

export async function updateAiMemory(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { aiMemory } = req.body;

  try {
    const updated = await prisma.group.update({
      where: { id: groupId },
      data: { aiMemory: aiMemory || "" },
      select: { aiMemory: true }
    });

    return res.json({
      message: "Group AI collective memory context updated",
      aiMemory: updated.aiMemory
    });
  } catch (error: any) {
    return res.status(500).json({ error: "Failed to update group AI memory" });
  }
}

export async function queryGroupAi(req: AuthenticatedRequest, res: Response) {
  const { groupId } = req.params;
  const { prompt } = req.body;

  if (!prompt) return res.status(400).json({ error: "Prompt is required" });

  try {
    const group = await prisma.group.findUnique({
      where: { id: groupId },
      select: { name: true, description: true, aiMemory: true }
    });

    if (!group) return res.status(404).json({ error: "Group workspace not found" });

    // Prepare system payload using the shared group context and AI memory
    const systemPrompt = `You are Lyra, a collaborative engineering AI workspace co-pilot.
Current Workspace: ${group.name}
Description: ${group.description}
Shared Team Knowledge Memory: ${group.aiMemory || "None yet."}

Answer the user's prompt helpfully, professionally, and compactly. Suggest executable blueprints if applicable.`;

    // Direct fetch call to Gemini API
    if (!GEMINI_API_KEY) {
      return res.json({
        content: `[Demo Mode - Gemini API Key is missing on Server]
I received your prompt regarding "${group.name}":
"${prompt}"
Please configure your GEMINI_API_KEY in the server environment variables for full live responses.`
      });
    }

    const response = await fetch(
      `https://generativelanguage.googleapis.com/v1beta/models/gemini-1.5-flash:generateContent?key=${GEMINI_API_KEY}`,
      {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({
          contents: [
            {
              role: "user",
              parts: [{ text: `${systemPrompt}\n\nUser Question: ${prompt}` }]
            }
          ]
        })
      }
    );

    const data = await response.json();
    const replyText = data.candidates?.[0]?.content?.parts?.[0]?.text || "Unable to fetch content from Gemini.";

    return res.json({ content: replyText });
  } catch (error: any) {
    console.error("AI Assistant Error:", error);
    return res.status(500).json({ error: "An error occurred during collaborative AI processing" });
  }
}
