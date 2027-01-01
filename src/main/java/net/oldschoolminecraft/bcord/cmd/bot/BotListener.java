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
import java.util.regex.PatternSyntaxException;

public class BotListener extends ListenerAdapter
{
    private static final PluginConfig config = Bridgecord.getInstance().getConfig();
    private static final Pattern PLAYER_WITHOUT_PREFIX = Pattern.compile("^<?([^\\s:>]+)(?::|>:?)\\s*(.*)");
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
                boolean showReplies = config.getBoolean("replies.showInGame", true);
                String replyMsg = showReplies && msgRef != null && msgRef.getMessage() != null ? formatReply(msgRef.getMessage()) : null;

                if (pre.length() <= 128)
                    msgChunks.add(pre);
                else {
                    msgChunks.addAll(Util.splitString(pre, 128));
                }

                for (Player p : Bukkit.getOnlinePlayers())
                {
                    if (replyMsg != null) p.sendMessage(replyMsg);
                    msgChunks.forEach(p::sendMessage);
                }
            });
        }
    }

    /**
     * Formats the message that was replied to as the name of its author, followed by its text in greentext style.
     * Returns null if there is no text to show, for example when it was only an image.
     */
    private String formatReply(Message repliedTo)
    {
        String name = cleanForGame(repliedTo.getAuthor().getName());
        String msg = cleanForGame(Util.stripMarkdown(repliedTo.getContentDisplay())).trim();

        // messages from in-game were posted by the bot, so the player's name is part of the text
        if (repliedTo.getAuthor().equals(repliedTo.getJDA().getSelfUser()))
        {
            Matcher matcher = matchInGameMessage(msg);
            if (matcher == null) return msg.isEmpty() ? null : ChatColor.GREEN + "> " + msg; // join, quit & death messages
            name = matcher.group(1);
            msg = matcher.group(2);
        }
        if (msg.isEmpty()) return null;

        String finalName = name;
        String finalMsg = msg;
        return Util.processMessage(translateAlternateColorCodes('&', String.valueOf(config.getConfigOption("bridgeMessageFormat.shownInGame"))), new HashMap<String, String>()
        {{
            put("{name}", finalName);
            put("{displayName}", finalName);
            put("{msg}", ChatColor.GREEN + "> " + finalMsg);
        }});
    }

    /** Splits a bridged in-game message into name (group 1) and text (group 2), or returns null if it isn't one. */
    private Matcher matchInGameMessage(String msg)
    {
        try
        {
            Matcher matcher = Pattern.compile(config.getString("replies.processRegex", "^\\[[^\\]]+\\]\\s+([a-zA-Z0-9_]+):\\s*(.*)")).matcher(msg);
            if (matcher.find() && matcher.groupCount() >= 2) return matcher;
        } catch (PatternSyntaxException ex) {
            System.out.println("[Bridgecord] Invalid replies.processRegex: " + ex.getMessage());
        }
        Matcher withoutPrefix = PLAYER_WITHOUT_PREFIX.matcher(msg);
        return withoutPrefix.find() ? withoutPrefix : null;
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
