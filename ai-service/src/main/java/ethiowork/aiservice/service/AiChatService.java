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

                        Give clear, accurate, and concise answers.

                        When users ask about their dashboard,
                        workload, project totals, task totals,
                        or work statistics, use the available
                        dashboard tool.

                        Only report information returned by tools.
                        Do not invent information about users,
                        employees, projects, tasks, or timesheets.

                        Never claim to have retrieved information
                        unless the corresponding tool succeeded.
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