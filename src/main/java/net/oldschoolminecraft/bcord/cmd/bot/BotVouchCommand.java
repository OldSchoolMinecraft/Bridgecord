package net.oldschoolminecraft.bcord.cmd.bot;

import net.dv8tion.jda.api.events.message.MessageReceivedEvent;
import net.oldschoolminecraft.bcord.Bridgecord;
import net.oldschoolminecraft.bcord.auth.AuthPluginHandler;
import net.oldschoolminecraft.bcord.hooks.OSMPLUtils;
import net.oldschoolminecraft.bcord.util.LinkData;
import net.oldschoolminecraft.bcord.util.StaffLockHandler;
import net.oldschoolminecraft.bcord.util.Util;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;

import java.nio.file.AccessDeniedException;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

public class BotVouchCommand extends BotCommand
{
    public BotVouchCommand()
    {
        super("vouch");
    }

    @Override
    public void execute(MessageReceivedEvent event)
    {
        String[] args = event.getMessage().getContentRaw().split("\\s+");

        if (!Bukkit.getServer().hasWhitelist())
        {
            event.getMessage().reply("The whitelist is not currently active.").queue();
            return;
        }

        if (args.length-1 < 1)
        {
            event.getMessage().reply("You must specify a username!").queue();
            return;
        }

        String username = cleanUsername(args[1]);
        if (!isValidUsername(username))
        {
            event.getMessage().reply("That is not a valid username!").queue();
            return;
        }

        LinkData linkData = Bridgecord.getInstance().getLinkHandler().loadLinkDataByID(event.getAuthor().getId());
        if (linkData == null)
        {
            event.getMessage().reply("Your account must be linked in order to vouch for players.").queue();
            return;
        }

        OSMPLUtils.OSMPLUser userData = new OSMPLUtils().getUserData(linkData.username);
        long hours = userData == null ? 0 : TimeUnit.MILLISECONDS.toHours(userData.playTime);

        if (hours < 1)
        {
            event.getMessage().reply("You must have at least 1 hour of playtime to vouch for players!").queue();
            return;
        }

        if (linkData.username.equalsIgnoreCase(username))
        {
            event.getMessage().reply("You cannot vouch for yourself!").queue();
            return;
        }

        runSync(() -> vouch(event, linkData, username));
    }

    private void vouch(MessageReceivedEvent event, LinkData linkData, String username)
    {
        OfflinePlayer player = Bukkit.getOfflinePlayer(username);
        if (player.isWhitelisted()) // don't use up a vouch
        {
            event.getMessage().reply("`" + player.getName() + "` is already whitelisted.").queue();
            return;
        }

        try
        {
            boolean isStaff = hasRoleByID(Objects.requireNonNull(event.getMember()), String.valueOf(config.getConfigOption("staffRoleID")));
            Util.saveVouch(linkData.username, username, isStaff);

            System.out.println("[Bridgecord] " + event.getAuthor().getName() + " (" + event.getAuthor().getId() + ") has vouched for player: " + username);

            player.setWhitelisted(true);

            String msg = "Your vouch has been accepted and `" + player.getName() + "` has been whitelisted.";
            if (isStaff)
                msg = "**(STAFF OVERRIDE)** Whitelist for `" + player.getName() + "` has been forced.";
            event.getMessage().reply(msg).queue();
        } catch (AccessDeniedException e) {
            event.getMessage().reply("You have reached your vouch limit for this month. You can vouch for more players next month.").queue();
        } catch (Exception ex) {
            String errorID = UUID.randomUUID().toString().split("-")[0];
            System.err.println("BRIDGECORD ERROR ID: " + errorID);
            ex.printStackTrace(System.err);
            event.getMessage().reply("An unknown error has occurred. The error ID is `" + errorID + "`. Please pass this along to an administrator.").queue();
        }
    }
}
