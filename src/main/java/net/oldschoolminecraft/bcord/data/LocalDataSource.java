package net.oldschoolminecraft.bcord.data;

import com.google.gson.Gson;
import net.oldschoolminecraft.bcord.util.LinkData;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;

public class LocalDataSource extends AbstractDataSource
{
    private static final Gson gson = new Gson();

    private File sourceDir;

    public LocalDataSource(File sourceDir)
    {
        this.sourceDir = sourceDir;
    }

    @Override
    protected LinkData loadDiscordLinkData(String username)
    {
        File file = new File(sourceDir, "discord/" + username + ".json");
        file.getParentFile().mkdirs();
        try (FileReader reader = new FileReader(file))
        {
            return gson.fromJson(reader, LinkData.class);
        } catch (Exception e) {
            e.printStackTrace();
            return null;
        }
    }

    @Override
    public void linkDiscordAccount(String username, String discordID)
    {
        File file = new File(sourceDir, "discord/" + username + ".json");
        file.getParentFile().mkdirs();
        try (FileWriter writer = new FileWriter(file))
        {
            gson.toJson(new LinkData(discordID, username, "N/A", System.currentTimeMillis()), writer);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    @Override
    public void shutdown() {}
}
