package net.oldschoolminecraft.bcord.auth;

import com.oldschoolminecraft.osas.OSAS;
import com.oldschoolminecraft.osas.Util;
import com.oldschoolminecraft.osas.impl.fallback.Account;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

public class OSASHandler implements AuthPluginHandler
{
    private OSAS osas;

    public OSASHandler()
    {
        try
        {
            osas = (OSAS) Bukkit.getPluginManager().getPlugin("OSAS");
        } catch (Exception ignored) {} // not installed
    }

    public void authenticate(String username, String ip) throws AuthHandlerException
    {
        if (!isInstalled()) throw new AuthHandlerException("OSAS is not installed");
        if (!osas.fallbackManager.isRegistered(username.toLowerCase())) throw new AuthHandlerException("User account is not registered"); // prevent unregistered users from bypassing auth
        if (osas.fallbackManager.isAuthenticated(username.toLowerCase()) && !osas.fallbackManager.isFrozen(username.toLowerCase())) return; // do not authenticate if already authenticated & not frozen
        Player player = Bukkit.getPlayerExact(username); // getPlayer also matches longer names, which would load the inventory onto someone else
        if (player == null) throw new AuthHandlerException("Player is not online!");
        osas.fallbackManager.authenticatePlayer(username.toLowerCase());
        osas.fallbackManager.unfreezePlayer(username.toLowerCase());
        // this ensures that players using !auth have their inventory loaded correctly.
        // if this isn't done, inventory data could be lost.
        Util.loadInventory(player);
    }

    public void deleteAccount(String username) throws AuthHandlerException
    {
        if (!isInstalled()) throw new AuthHandlerException("OSAS is not installed");
        osas.fallbackManager.deleteAccount(username.toLowerCase());
    }

    @Override
    public void updatePassword(String username, String newPassword) throws AuthHandlerException
    {
        if (!isInstalled()) throw new AuthHandlerException("OSAS is not installed");
        if (!osas.fallbackManager.isRegistered(username.toLowerCase())) throw new AuthHandlerException("Player is not registered");
        boolean wasLoggedIn = osas.fallbackManager.isAuthenticated(username.toLowerCase());
        Account account = osas.fallbackManager.getAccount(username.toLowerCase());
        String[] updatedPwdHash = Util.hash(newPassword);
        account.password = updatedPwdHash[0];
        account.salt = updatedPwdHash[1];
        account.approved = false;
        osas.fallbackManager.updateAccount(account);
        Player player = Bukkit.getPlayerExact(username);
        // someone still at the login screen has an empty inventory, because OSAS already saved and cleared it.
        // saving it again would overwrite their real inventory with the empty one.
        if (player != null && wasLoggedIn)
        {
            osas.fallbackManager.deauthenticatePlayer(username.toLowerCase());
            osas.fallbackManager.freezePlayer(username.toLowerCase());
            // when they reset their password, it logs them out.
            // so we need to make sure their inventory is saved and cleared
            // in order to match the state of being logged out normally
            Util.saveInventory(player, false);
        }
    }

    public JavaPlugin getPlugin() throws AuthHandlerException
    {
        return osas;
    }

    public boolean isAuthorized(String username)
    {
        return osas.fallbackManager.isAuthenticated(username.toLowerCase());
    }

    public boolean isRegistered(String username)
    {
        return osas.fallbackManager.isRegistered(username.toLowerCase());
    }

    public boolean isInstalled()
    {
        return osas != null;
    }
}
