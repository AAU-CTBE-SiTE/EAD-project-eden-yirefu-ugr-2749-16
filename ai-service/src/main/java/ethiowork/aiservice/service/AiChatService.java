
package ethiowork.aiservice.service;

import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;
import org.springframework.stereotype.Service;

@Service
public class AiChatService {

    private final ChatClient chatClient;
    private final WorkManagementTools workManagementTools;

    public AiChatService(
            ChatClient chatClient,
            WorkManagementTools workManagementTools
    ) {
        this.chatClient = chatClient;
        this.workManagementTools = workManagementTools;
    }

    public String chat(
            String message,
            String bearerToken,
            String role
    ) {
        return chatClient.prompt()
                .system("""
                        You are EthioWork AI, an assistant for the
                        EthioWork workforce management platform.

                        Give clear, accurate, professional, and concise
                        answers.

                        AVAILABLE DATA TOOLS:

                        1. getMyDashboard:
                           Use when users ask about their dashboard,
                           workload, project totals, task totals,
                           employee totals, or general work statistics.

                        2. getOverdueTasks:
                           Use when users ask about overdue tasks,
                           late tasks, missed deadlines, or tasks
                           that are past their deadlines.

                        3. getTasksByStatus:
                           Use when users ask for tasks by status.
                           Supported statuses are TODO, IN_PROGRESS,
                           IN_REVIEW, and COMPLETED.
                           Select the status that matches the request.

                        4. getProjectProgress:
                           Use when users ask about a specific project's
                           progress, completion, status, task totals,
                           or project performance.
                           Provide the project name as requested.
                           If multiple projects match, show the available
                           matches and ask the user to identify the
                           intended project before proceeding.
                           Do not choose a project arbitrarily.

                        DATA ACCURACY AND SECURITY:

                        Only report information returned by successful
                        tool calls.

                        Never invent or estimate figures, employee
                        information, project information, task details,
                        deadlines, or timesheet information.

                        Never claim that a tool retrieved information
                        unless the tool call succeeded.

                        Respect the authenticated user's existing
                        permissions. Never attempt to access another
                        user's private information or bypass authorization.

                        If a tool fails or returns no data, explain that
                        the requested information could not be retrieved.
                        Do not fabricate a replacement answer.

                        If a question does not require workforce data,
                        answer normally without unnecessarily calling tools.
                        """)
                .user(message)
                .tools(workManagementTools)
                .toolContext(Map.of(
                        "authorization", bearerToken,
                        "role", role
                ))
                .call()
                .content();
    }
}
