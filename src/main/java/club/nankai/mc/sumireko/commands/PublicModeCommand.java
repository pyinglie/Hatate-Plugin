package club.nankai.mc.sumireko.commands;

import club.nankai.mc.sumireko.SumirekoPlugin;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

/**
 * Handles /publicmode command
 */
public class PublicModeCommand implements CommandExecutor {

    private final SumirekoPlugin plugin;

    public PublicModeCommand(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行！");
            return true;
        }

        if (!player.hasPermission("sumireko.publicmode")) {
            String message = ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能"));
            player.sendMessage(message);
            return true;
        }

        if (args.length == 0) {
            // Toggle mode
            boolean newMode = plugin.getPlayerModeManager().togglePublicMode(player);
            return true;
        }

        String arg = args[0].toLowerCase();
        boolean targetMode;

        switch (arg) {
            case "on":
            case "true":
            case "enable":
            case "公开":
                targetMode = true;
                break;
            case "off":
            case "false":
            case "disable":
            case "私密":
                targetMode = false;
                break;
            case "status":
            case "状态":
                String statusMessage = ChatColor.AQUA + "[Sumireko] 当前聊天模式: " +
                        ChatColor.WHITE + plugin.getPlayerModeManager().getModeStatus(player);
                player.sendMessage(statusMessage);
                return true;
            default:
                player.sendMessage(ChatColor.RED + "用法: /publicmode [on|off|status]");
                return true;
        }

        plugin.getPlayerModeManager().setPublicMode(player, targetMode);

        String messageKey = targetMode ? "chat.messages.public_mode_enabled" : "chat.messages.public_mode_disabled";
        String message = plugin.getConfig().getString(messageKey,
                targetMode ? "&a[Sumireko] 公开聊天模式已启用" : "&c[Sumireko] 私密聊天模式已启用");

        player.sendMessage(ChatColor.translateAlternateColorCodes('&', message));

        return true;
    }
}