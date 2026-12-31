package net.oldschoolminecraft.bcord.cmd.bot;

import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.User;
import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.oldschoolminecraft.bcord.Bridgecord;
import net.oldschoolminecraft.bcord.util.MessagePipe;
import net.oldschoolminecraft.bcord.util.ThrowablePipe;
import net.oldschoolminecraft.bcord.util.PluginConfig;
import org.bukkit.Bukkit;

public abstract class BotCommand
{
    protected final PluginConfig config = Bridgecord.getInstance().getConfig();
    protected final String cmdPrefix = String.valueOf(config.getConfigOption("commands.prefix"));
    private final BotCommandConfig cmdConfig;
    private String usageMessage;

    public BotCommand(String label)
    {
        cmdConfig = new BotCommandConfig(config, label);
    }

    /** Runs off the main thread. Use {@link #runSync} for anything that changes players or the server. */
    public abstract void execute(MessageReceivedEvent event);

    protected void runSync(Runnable runnable)
    {
        Bukkit.getScheduler().scheduleSyncDelayedTask(Bridgecord.getInstance(), runnable);
    }

    /**
     * Removes markdown characters that can't be part of a username (including escapes, e.g. "Xx\_CatSlime\_xX").
     * Underscores are valid in usernames, so they are always kept.
     */
    protected String cleanUsername(String input)
    {
        return input.replaceAll("[\\\\`*~|]", "");
    }

    protected boolean isValidUsername(String username)
    {
        return !username.isEmpty() && username.length() <= 16;
    }

    public void respond(Message dcMsg, String replyMsg, boolean reply)
    {
        if (reply)
            dcMsg.reply(replyMsg).queue();
        else dcMsg.getChannel().sendMessage(replyMsg).queue();
    }

    public void queueDM(User user, String message)
    {
        queueDM(user, message, null, null);
    }

    public void queueDM(User user, String message, MessagePipe successPipe, ThrowablePipe errorPipe)
    {
        user.openPrivateChannel().flatMap(channel -> channel.sendMessage(message)).queue((msg) ->
        {
            if (successPipe != null) successPipe.flush(msg);
        }, (exception) ->
        {
            if (errorPipe != null) errorPipe.flush(exception);
        });
    }

    public boolean stringMatches(String input, String... matches)
    {
        for (String match : matches)
            if (input.equalsIgnoreCase(match)) return true;
        return false;
    }

    public void setUsageMessage(String message)
    {
        this.usageMessage = message;
    }

    public void sendUsageMessage(Message dcMsg, boolean reply)
    {
        if (reply) dcMsg.reply(usageMessage).queue();
        else dcMsg.getChannel().sendMessage(usageMessage).queue();
    }

    public boolean hasRoleByID(Member member, String roleId)
    {
        // compared as text, because looking up an unset placeholder ID would throw
        return member != null && member.getRoles().stream().anyMatch(role -> role.getId().equals(roleId));
    }

    public BotCommandConfig getConfig()
    {
        return cmdConfig;
    }
}
