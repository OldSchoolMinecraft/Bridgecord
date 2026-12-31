package net.oldschoolminecraft.bcord.util;

import com.google.gson.Gson;
import net.dv8tion.jda.api.utils.MarkdownSanitizer;
import net.oldschoolminecraft.bcord.Bridgecord;
import net.oldschoolminecraft.bcord.auth.*;
import org.bukkit.ChatColor;
import org.bukkit.entity.Player;

import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.AccessDeniedException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Util
{
    private static Random rng = new SecureRandom();
    private static Gson gson = new Gson();
    private static final int MONTHLY_VOUCH_LIMIT = 5;

    // stands in for underscores that must survive markdown stripping (private use character, never typed normally)
    private static final char KEPT_UNDERSCORE = '\uE000';
    // code, links and escaped underscores: nothing in these is underscore formatting
    private static final Pattern LITERAL_UNDERSCORES = Pattern.compile("```.*?```|`[^`]+`|https?://\\S+|\\\\_", Pattern.DOTALL);
    // _italic_, __underline__ and ___both___, but only around whole words, so Xx_CatSlime_xX is not a match
    private static final Pattern UNDERSCORE_FORMATTING = Pattern.compile("(?<![A-Za-z0-9_])(_{1,3})(?=[^\\s_])(.+?)(?<=[^\\s_])\\1(?![A-Za-z0-9_])", Pattern.DOTALL);

    private static final List<AuthPluginHandler> SUPPORTED_AUTH_HANDLERS = new ArrayList<>();

    static
    {
        try
        {
            SUPPORTED_AUTH_HANDLERS.add(new OSASHandler());
        } catch (NoClassDefFoundError ignored) {} // not installed

        try
        {
            SUPPORTED_AUTH_HANDLERS.add(new AuthMeHandler());
        } catch (NoClassDefFoundError ignored) {} // not installed

        try
        {
            SUPPORTED_AUTH_HANDLERS.add(new xAuthHandler());
        } catch (NoClassDefFoundError ignored) {} // not installed
    }

    public static String stripUnprocessedColor(String input)
    {
        return input == null ? null : input.replaceAll("(?i)&[0-F]", "");
    }

    public static String stripAllColor(String input)
    {
        return ChatColor.stripColor(stripUnprocessedColor(input));
    }

    /**
     * Strips Discord markdown like JDA's getContentStripped(), but keeps underscores that are part of a word or username.
     */
    public static String stripMarkdown(String input)
    {
        if (input == null) return null;

        Matcher literals = LITERAL_UNDERSCORES.matcher(input);
        StringBuffer sb = new StringBuffer();
        while (literals.find())
        {
            String literal = literals.group().equals("\\_") ? "_" : literals.group();
            literals.appendReplacement(sb, Matcher.quoteReplacement(literal.replace('_', KEPT_UNDERSCORE)));
        }
        String output = literals.appendTail(sb).toString();

        for (int i = 0; i < 3; i++) // repeat for nested formatting
            output = UNDERSCORE_FORMATTING.matcher(output).replaceAll("$2");

        output = MarkdownSanitizer.sanitize(output.replace('_', KEPT_UNDERSCORE));
        return output.replace(KEPT_UNDERSCORE, '_');
    }

    public static AuthPluginHandler selectAuthPlugin()
    {
        for (AuthPluginHandler handler : SUPPORTED_AUTH_HANDLERS)
            if (handler.isInstalled()) return handler;
        throw new RuntimeException("No supported auth plugins installed");
    }

    public static List<String> splitString(String input, int nbrOfChars)
    {
        List<String> chunks = new ArrayList<>();
        for (int i = 0; i < input.length(); i += nbrOfChars)
        {
            String part = input.substring(i, Math.min(input.length(), i + nbrOfChars));
            chunks.add(part);
        }
        return chunks;
    }

    public static String generateString(String characters, int length)
    {
        char[] text = new char[length];
        for (int i = 0; i < length; i++) text[i] = characters.charAt(rng.nextInt(characters.length()));
        return new String(text);
    }

    public static String generateSecurePassword()
    {
        return generateString("abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789", 12);
    }

    public static String processMessage(String message, HashMap<String, String> data)
    {
        String pre = message;
        for (String key : data.keySet())
            pre = pre.replace(key, data.get(key) == null ? "" : data.get(key));
        return pre;
    }

    private static boolean isFromThisMonth(File vouchFile)
    {
        long timestamp = vouchFile.lastModified();
        try (FileReader reader = new FileReader(vouchFile))
        {
            VouchRecord record = gson.fromJson(reader, VouchRecord.class);
            if (record != null && record.timestamp > 0) timestamp = record.timestamp;
        } catch (Exception ignored) {} // unreadable record, go by the file's own date
        return YearMonth.from(Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault())).equals(YearMonth.now());
    }

    public static void saveVouch(String voucher, String vouched, boolean staffVouch) throws IOException
    {
        if (staffVouch) return; // don't save the vouch or throw exception, just return.

        File vouchDir = new File(Bridgecord.getInstance().getDataFolder(), "vouchers/" + voucher + "/");
        if (!vouchDir.getParentFile().exists()) vouchDir.getParentFile().mkdirs();
        if (!vouchDir.exists()) vouchDir.mkdirs();
        File[] vouches = Objects.requireNonNull(vouchDir.listFiles());
        // the limit resets every month, older vouches are kept as a record
        if (Arrays.stream(vouches).filter(Util::isFromThisMonth).count() >= MONTHLY_VOUCH_LIMIT) throw new AccessDeniedException("The voucher has already reached their vouch limit: " + voucher);
        File vouchFile = new File(vouchDir, voucher + "." + (vouches.length + 1) + "." + ".json");
        if (!vouchFile.createNewFile()) throw new IOException("Failed to create vouch");
        try (FileWriter writer = new FileWriter(vouchFile))
        {
            VouchRecord vouchRecord = new VouchRecord(vouched);
            gson.toJson(vouchRecord, writer);
        }
    }
}
