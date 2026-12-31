package net.oldschoolminecraft.bcord.cmd.bot;

import net.dv8tion.jda.api.entities.*;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.oldschoolminecraft.bcord.Bridgecord;
import net.oldschoolminecraft.bcord.cmd.StaffLockCommand;
import net.oldschoolminecraft.bcord.util.*;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class BotListener extends ListenerAdapter
{
    private static final PluginConfig config = Bridgecord.getInstance().getConfig();
    // replaced as a whole on reload, because Discord events arrive on another thread
    private volatile String cmdPrefix;
    private volatile List<BotCommand> botCommands = Collections.emptyList();

    public BotListener()
    {
        reloadCommands();
    }

    public void reloadCommands()
    {
        boolean linkingFeaturesEnabled = config.getBoolean("discordLinking.enabled", true);

        List<BotCommand> commands = new ArrayList<>();
        commands.add(new BotListCommand());
        if (linkingFeaturesEnabled)
        {
            commands.add(new BotLinkCommand());
            commands.add(new BotResetCommand());
            commands.add(new BotAuthCommand());
            commands.add(new BotStaffLockCommand());
            commands.add(new BotVouchCommand());
            commands.add(new BotWhitelistCommand());
            // commands.add(new BotMFACommand());
        }
        cmdPrefix = String.valueOf(config.getConfigOption("commands.prefix"));
        botCommands = commands;
    }

    public void onMessageReceived(@NotNull MessageReceivedEvent event)
    {
        if (event.getAuthor().isBot()) return;
        if (event.getAuthor().isSystem()) return;
        if (event.getMessage().isWebhookMessage()) return;
        if (!event.isFromGuild()) return; // commands need a server member, which direct messages don't have

        String strippedMsg = event.getMessage().getContentStripped();
        if (strippedMsg.startsWith(cmdPrefix))
        {
            boolean hasArgs = strippedMsg.contains(" ");
            String[] parts = hasArgs ? strippedMsg.split(" ") : new String[] { strippedMsg };
            String guildID = event.getGuild().getId();
            for (BotCommand cmd : botCommands)
            {
                boolean enabled = cmd.getConfig().isEnabled();
                boolean primaryServerOnly = cmd.getConfig().isPrimaryServerOnly();
                boolean isFromPrimaryServer = guildID.equals(config.getString("primaryServerID"));
                String labelMatch = cmdPrefix + cmd.getConfig().getLabel();
                String label = parts[0];

                if (label.equalsIgnoreCase(labelMatch))
                {
                    if (!enabled)
                    {
                        System.out.println("[Bridgecord] Discord user attempted to execute a disabled command: " + strippedMsg);
                        continue;
                    }

                    if (primaryServerOnly && !isFromPrimaryServer)
                    {
                        System.out.println("[Bridgecord] Discord user attempted to execute a primary-only command from a non-primary server: " + strippedMsg);
                        continue;
                    }

                    System.out.println("[Bridgecord] Discord user executed bot command: " + strippedMsg);
                    asyncImmediately(() -> cmd.execute(event));
                    return;
                }
            }

            System.out.println("[Bridgecord] Discord user attempted unknown bot command: " + strippedMsg);
        }

        List<String> channelIDs = config.getStringList("bridgeChannelIDs", Collections.emptyList());
        // read bridge messages from all configured channel IDs
        if (channelIDs.contains(event.getChannel().getId())) //if (event.getChannel().getId().equals(String.valueOf(config.getConfigOption("bridgeChannelID"))))
        {
            asyncImmediately(() ->
            {
                ArrayList<String> msgChunks = new ArrayList<>();

                //TODO: check if user has custom display name, and process accordingly -- check color role config & validate

                String pre = Util.processMessage(translateAlternateColorCodes('&', String.valueOf(config.getConfigOption("bridgeMessageFormat.shownInGame"))), new HashMap<String, String>()
                {{
                    put("{name}", cleanForGame(event.getAuthor().getName()));
                    put("{displayName}", cleanForGame(event.getAuthor().getName()));
                    put("{msg}", cleanForGame(Util.stripMarkdown(event.getMessage().getContentDisplay())));
                }});

                MessageReference msgRef = event.getMessage().getMessageReference();
                boolean addReply = config.getBoolean("replies.showInGame", true) && msgRef != null && msgRef.getMessage() != null;
                String replyMsg = addReply ? formatReply(msgRef.getMessage().getContentRaw()) : "";

                if (pre.length() <= 128)
                    msgChunks.add(pre);
                else {
                    msgChunks.addAll(Util.splitString(pre, 128));
                }

                for (Player p : Bukkit.getOnlinePlayers())
                {
                    if (addReply) p.sendMessage(replyMsg);
                    msgChunks.forEach(p::sendMessage);
                }
            });
        }
    }

    private String formatReply(String replyMsgRaw)
    {
        if (config.getBoolean("replies.process", false))
        {
            Pattern pattern = Pattern.compile(config.getString("replies.processRegex", "^\\[[^\\]]+\\]\\s+([a-zA-Z0-9_]+):\\s*(.*)"));
            Matcher matcher = pattern.matcher(replyMsgRaw);
            if (matcher.find() && matcher.groupCount() >= 2)
            {
                return Util.processMessage(translateAlternateColorCodes('&', String.valueOf(config.getConfigOption("bridgeMessageFormat.shownInGame"))), new HashMap<String, String>()
                {{
                    put("{name}", cleanForGame(matcher.group(1)));
                    put("{displayName}", cleanForGame(matcher.group(1)));
                    put("{msg}", ChatColor.GREEN + "> " + cleanForGame(matcher.group(2)));
                }});
            }
        }
        return cleanForGame(replyMsgRaw);
    }

    /** Removes color codes and line breaks, which in-game chat can't display. */
    private String cleanForGame(String input)
    {
        if (input == null) return "";
        return Util.stripAllColor(input).replace("\u00A7", "").replaceAll("\\s*[\\r\\n]+\\s*", " ");
    }

    private String translateAlternateColorCodes(char altColorChar, String textToTranslate)
    {
        char[] b = textToTranslate.toCharArray();

        for(int i = 0; i < b.length - 1; ++i) {
            if (b[i] == altColorChar && "0123456789AaBbCcDdEeFfKkLlMmNnOoRr".indexOf(b[i + 1]) > -1) {
                b[i] = 167;
                b[i + 1] = Character.toLowerCase(b[i + 1]);
            }
        }

        return new String(b);
    }

    public void respond(Message dcMsg, String replyMsg, boolean reply)
    {
        if (reply)
            dcMsg.reply(replyMsg).queue();
        else dcMsg.getChannel().sendMessage(replyMsg).queue();
    }

    private void asyncImmediately(Runnable runnable)
    {
        Bukkit.getScheduler().scheduleAsyncDelayedTask(Bridgecord.getInstance(), runnable, 0L);
    }
}
