package club.nankai.mc.sumireko.commands;

import club.nankai.mc.sumireko.SumirekoPlugin;
import club.nankai.mc.sumireko.data.Region;
import club.nankai.mc.sumireko.data.PlayerSelection;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.io.File;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Handles /airegion command and its subcommands
 */
public class AIRegionCommand implements CommandExecutor, TabCompleter {

    private final SumirekoPlugin plugin;
    private final List<String> subcommands = Arrays.asList("set", "bind", "list", "remove", "info", "tool", "export", "reload", "cooldown", "camera");

    public AIRegionCommand(SumirekoPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }

        String subcommand = args[0].toLowerCase();

        switch (subcommand) {
            case "set":
                return handleSetCommand(sender, args);
            case "bind":
                return handleBindCommand(sender, args);
            case "list":
                return handleListCommand(sender, args);
            case "remove":
            case "delete":
                return handleRemoveCommand(sender, args);
            case "info":
                return handleInfoCommand(sender, args);
            case "tool":
                return handleToolCommand(sender, args);
            case "export":
                return handleExportCommand(sender, args);
            case "reload":
                return handleReloadCommand(sender, args);
            case "test":
                return handleTestCommand(sender, args);
            case "debug":
                return handleDebugCommand(sender, args);
            case "cooldown":
                return handleCooldownCommand(sender, args);
            case "camera":
                return handleCameraCommand(sender, args);
            default:
                sendHelp(sender);
                return true;
        }
    }

    private boolean handleSetCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行！");
            return true;
        }

        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion set <区域名称>");
            return true;
        }

        Player player = (Player) sender;
        String regionName = args[1];

        return plugin.getRegionManager().createRegion(player, regionName);
    }

    private boolean handleBindCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行！");
            return true;
        }

        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion bind <区域名称> <问题内容>");
            return true;
        }

        Player player = (Player) sender;
        String regionName = args[1];
        String question = String.join(" ", Arrays.copyOfRange(args, 2, args.length));

        return plugin.getRegionManager().bindRegionQuestion(player, regionName, question);
    }

    private boolean handleListCommand(CommandSender sender, String[] args) {
        Collection<Region> regions = plugin.getRegionManager().getAllRegions();

        if (regions.isEmpty()) {
            sender.sendMessage(ChatColor.YELLOW + "[Sumireko] 当前没有任何区域");
            return true;
        }

        sender.sendMessage(ChatColor.GREEN + "=== Sumireko 区域列表 ===");
        for (Region region : regions) {
            sender.sendMessage(ChatColor.AQUA + "• " + region.getName() +
                    ChatColor.GRAY + " (世界: " + region.getWorldName() +
                    ", 体积: " + region.getVolume() + " 方块)");

            if (args.length > 1 && args[1].equalsIgnoreCase("detailed")) {
                sender.sendMessage(ChatColor.GRAY + "  问题: " + region.getQuestion());
                sender.sendMessage(ChatColor.GRAY + "  创建者: " + region.getCreatedBy());
                sender.sendMessage(ChatColor.GRAY + "  创建时间: " + new Date(region.getCreatedTime()));
            }
        }

        return true;
    }

    private boolean handleRemoveCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行！");
            return true;
        }

        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion remove <区域名称>");
            return true;
        }

        Player player = (Player) sender;
        String regionName = args[1];

        return plugin.getRegionManager().removeRegion(player, regionName);
    }

    private boolean handleInfoCommand(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion info <区域名称>");
            return true;
        }

        String regionName = args[1];
        Region region = plugin.getRegionManager().getRegion(regionName);

        if (region == null) {
            sender.sendMessage(ChatColor.RED + "[Sumireko] 区域 '" + regionName + "' 不存在");
            return true;
        }

        sender.sendMessage(ChatColor.GREEN + "=== 区域信息: " + region.getName() + " ===");
        sender.sendMessage(ChatColor.AQUA + "世界: " + ChatColor.WHITE + region.getWorldName());
        sender.sendMessage(ChatColor.AQUA + "位置1: " + ChatColor.WHITE +
                region.getMinX() + ", " + region.getMinY() + ", " + region.getMinZ());
        sender.sendMessage(ChatColor.AQUA + "位置2: " + ChatColor.WHITE +
                region.getMaxX() + ", " + region.getMaxY() + ", " + region.getMaxZ());
        sender.sendMessage(ChatColor.AQUA + "体积: " + ChatColor.WHITE + region.getVolume() + " 方块");
        sender.sendMessage(ChatColor.AQUA + "创建者: " + ChatColor.WHITE + region.getCreatedBy());
        sender.sendMessage(ChatColor.AQUA + "创建时间: " + ChatColor.WHITE + new Date(region.getCreatedTime()));
        sender.sendMessage(ChatColor.AQUA + "问题: " + ChatColor.WHITE + region.getQuestion());

        return true;
    }

    private boolean handleToolCommand(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            sender.sendMessage(ChatColor.RED + "此命令只能由玩家执行！");
            return true;
        }

        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        Player player = (Player) sender;
        plugin.getRegionManager().giveSelectionTool(player);

        return true;
    }

    private boolean handleExportCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        try {
            File exportFile = new File(plugin.getDataFolder(), "regions_export.txt");
            plugin.getDataManager().exportRegions(exportFile);
            sender.sendMessage(ChatColor.GREEN + "[Sumireko] 区域数据已导出到: " + exportFile.getName());
        } catch (Exception e) {
            sender.sendMessage(ChatColor.RED + "[Sumireko] 导出失败: " + e.getMessage());
            plugin.getLogger().severe("Failed to export regions: " + e.getMessage());
        }

        return true;
    }

    private boolean handleReloadCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        try {
            plugin.reloadPluginConfig();
            plugin.getDataManager().loadAllData();
            sender.sendMessage(ChatColor.GREEN + "[Sumireko] 配置和数据已重新加载");
        } catch (Exception e) {
            sender.sendMessage(ChatColor.RED + "[Sumireko] 重载失败: " + e.getMessage());
            plugin.getLogger().severe("Failed to reload: " + e.getMessage());
        }

        return true;
    }

    private boolean handleTestCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        sender.sendMessage(ChatColor.YELLOW + "[Sumireko] 正在测试 AI 连接...");

        plugin.getAIManager().testConnection()
                .whenComplete((success, throwable) -> {
                    plugin.getServer().getScheduler().runTask(plugin, () -> {
                        if (success) {
                            sender.sendMessage(ChatColor.GREEN + "[Sumireko] AI 连接测试成功！");
                        } else {
                            sender.sendMessage(ChatColor.RED + "[Sumireko] AI 连接测试失败，请检查配置");
                        }
                    });
                });

        return true;
    }

    private boolean handleCooldownCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion cooldown <info|clear> [玩家名/区域名]");
            return true;
        }

        String subAction = args[1].toLowerCase();

        switch (subAction) {
            case "info":
                return handleCooldownInfo(sender, args);
            case "clear":
                return handleCooldownClear(sender, args);
            default:
                sender.sendMessage(ChatColor.RED + "未知的冷却子命令: " + subAction);
                return true;
        }
    }

    private boolean handleCooldownInfo(CommandSender sender, String[] args) {
        boolean enabled = plugin.getConfig().getBoolean("regions.enable_cooldown", true);
        long cooldownTime = plugin.getConfig().getLong("regions.enter_cooldown", 300);

        sender.sendMessage(ChatColor.AQUA + "=== 区域冷却信息 ===");
        sender.sendMessage(ChatColor.WHITE + "冷却功能启用: " + (enabled ? "§a是" : "§c否"));
        sender.sendMessage(ChatColor.WHITE + "冷却时间: §f" + cooldownTime + " §7秒");

        Map<UUID, Map<String, Long>> cooldowns = plugin.getRegionManager().getCooldownInfo();
        sender.sendMessage(ChatColor.WHITE + "当前冷却记录数: §f" + cooldowns.size() + " §7个玩家");

        if (args.length > 2) {
            // 显示特定玩家的冷却信息
            String playerName = args[2];
            Player targetPlayer = plugin.getServer().getPlayer(playerName);
            if (targetPlayer != null) {
                UUID playerId = targetPlayer.getUniqueId();
                Map<String, Long> playerCooldowns = cooldowns.get(playerId);

                sender.sendMessage(ChatColor.YELLOW + "玩家 " + playerName + " 的冷却记录:");
                if (playerCooldowns == null || playerCooldowns.isEmpty()) {
                    sender.sendMessage(ChatColor.GRAY + "  无冷却记录");
                } else {
                    long currentTime = System.currentTimeMillis();
                    for (Map.Entry<String, Long> entry : playerCooldowns.entrySet()) {
                        long remainingTime = Math.max(0, (cooldownTime * 1000L) - (currentTime - entry.getValue())) / 1000L;
                        sender.sendMessage(ChatColor.WHITE + "  区域: §f" + entry.getKey() + " §7剩余: §f" + remainingTime + "s");
                    }
                }
            } else {
                sender.sendMessage(ChatColor.RED + "玩家 " + playerName + " 不在线");
            }
        }

        return true;
    }

    private boolean handleCooldownClear(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion cooldown clear <player|region> <名称>");
            return true;
        }

        String type = args[2].toLowerCase();
        if (args.length < 4) {
            sender.sendMessage(ChatColor.RED + "请指定要清理的玩家名或区域名");
            return true;
        }

        String name = args[3];

        switch (type) {
            case "player":
                Player targetPlayer = plugin.getServer().getPlayer(name);
                if (targetPlayer != null) {
                    plugin.getRegionManager().clearPlayerCooldowns(targetPlayer.getUniqueId());
                    sender.sendMessage(ChatColor.GREEN + "[Sumireko] 已清理玩家 " + name + " 的所有区域冷却");
                } else {
                    sender.sendMessage(ChatColor.RED + "玩家 " + name + " 不在线");
                }
                break;

            case "region":
                Region region = plugin.getRegionManager().getRegion(name);
                if (region != null) {
                    plugin.getRegionManager().clearRegionCooldowns(name);
                    sender.sendMessage(ChatColor.GREEN + "[Sumireko] 已清理区域 " + name + " 的所有玩家冷却");
                } else {
                    sender.sendMessage(ChatColor.RED + "区域 " + name + " 不存在");
                }
                break;

            default:
                sender.sendMessage(ChatColor.RED + "类型必须是 player 或 region");
                break;
        }

        return true;
    }

    private boolean handleCameraCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion camera <give|info|clear> [玩家名]");
            return true;
        }

        String subAction = args[1].toLowerCase();

        switch (subAction) {
            case "give":
                return handleCameraGive(sender, args);
            case "info":
                return handleCameraInfo(sender, args);
            case "clear":
                return handleCameraClear(sender, args);
            default:
                sender.sendMessage(ChatColor.RED + "未知的相机子命令: " + subAction);
                return true;
        }
    }

    private boolean handleCameraGive(CommandSender sender, String[] args) {
        if (args.length < 3) {
            if (sender instanceof Player) {
                // 给发送者相机
                Player player = (Player) sender;
                plugin.getCameraManager().giveCameraToPlayer(player);
                sender.sendMessage(ChatColor.GREEN + "[Sumireko] 已给予你相机");
            } else {
                sender.sendMessage(ChatColor.RED + "控制台使用请指定玩家名: /airegion camera give <玩家名>");
            }
            return true;
        }

        String playerName = args[2];
        Player targetPlayer = plugin.getServer().getPlayer(playerName);

        if (targetPlayer != null) {
            plugin.getCameraManager().giveCameraToPlayer(targetPlayer);
            sender.sendMessage(ChatColor.GREEN + "[Sumireko] 已给予玩家 " + playerName + " 相机");
        } else {
            sender.sendMessage(ChatColor.RED + "玩家 " + playerName + " 不在线");
        }

        return true;
    }

    private boolean handleCameraInfo(CommandSender sender, String[] args) {
        boolean cameraEnabled = plugin.getConfig().getBoolean("camera.enabled", true);
        long cameraCooldown = plugin.getConfig().getLong("camera.ai_explanation.cooldown", 120);

        sender.sendMessage(ChatColor.AQUA + "=== 相机功能信息 ===");
        sender.sendMessage(ChatColor.WHITE + "相机功能启用: " + (cameraEnabled ? "§a是" : "§c否"));
        sender.sendMessage(ChatColor.WHITE + "拍摄AI冷却时间: §f" + cameraCooldown + " §7秒");
        sender.sendMessage(ChatColor.WHITE + "最大检测距离: §f250 §7米");

        Map<UUID, Map<String, Long>> cameraCooldowns = plugin.getCameraManager().getCameraCooldownInfo();
        sender.sendMessage(ChatColor.WHITE + "当前相机冷却记录数: §f" + cameraCooldowns.size() + " §7个玩家");

        if (args.length > 2) {
            // 显示特定玩家的相机冷却信息
            String playerName = args[2];
            Player targetPlayer = plugin.getServer().getPlayer(playerName);
            if (targetPlayer != null) {
                UUID playerId = targetPlayer.getUniqueId();
                Map<String, Long> playerCameraCooldowns = cameraCooldowns.get(playerId);

                sender.sendMessage(ChatColor.YELLOW + "玩家 " + playerName + " 的相机冷却记录:");
                if (playerCameraCooldowns == null || playerCameraCooldowns.isEmpty()) {
                    sender.sendMessage(ChatColor.GRAY + "  无冷却记录");
                } else {
                    long currentTime = System.currentTimeMillis();
                    for (Map.Entry<String, Long> entry : playerCameraCooldowns.entrySet()) {
                        long remainingTime = Math.max(0, (cameraCooldown * 1000L) - (currentTime - entry.getValue())) / 1000L;
                        sender.sendMessage(ChatColor.WHITE + "  区域: §f" + entry.getKey() + " §7剩余: §f" + remainingTime + "s");
                    }
                }
            } else {
                sender.sendMessage(ChatColor.RED + "玩家 " + playerName + " 不在线");
            }
        }

        return true;
    }

    private boolean handleCameraClear(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion camera clear <玩家名>");
            return true;
        }

        String playerName = args[2];
        Player targetPlayer = plugin.getServer().getPlayer(playerName);

        if (targetPlayer != null) {
            plugin.getCameraManager().clearPlayerCameraCooldowns(targetPlayer.getUniqueId());
            sender.sendMessage(ChatColor.GREEN + "[Sumireko] 已清理玩家 " + playerName + " 的所有相机冷却");
        } else {
            sender.sendMessage(ChatColor.RED + "玩家 " + playerName + " 不在线");
        }

        return true;
    }

    private boolean handleDebugCommand(CommandSender sender, String[] args) {
        if (!sender.hasPermission("sumireko.admin")) {
            sender.sendMessage(ChatColor.translateAlternateColorCodes('&',
                    plugin.getConfig().getString("chat.messages.no_permission", "&c[Sumireko] 你没有权限使用此功能")));
            return true;
        }

        if (args.length < 2) {
            sender.sendMessage(ChatColor.RED + "用法: /airegion debug <save|load|info>");
            return true;
        }

        String subAction = args[1].toLowerCase();

        switch (subAction) {
            case "save":
                sender.sendMessage(ChatColor.YELLOW + "[调试] 强制保存数据...");
                plugin.getDataManager().forceSave();
                sender.sendMessage(ChatColor.GREEN + "[调试] 保存完成");
                break;

            case "load":
                sender.sendMessage(ChatColor.YELLOW + "[调试] 重新加载数据...");
                plugin.getDataManager().loadAllData();
                sender.sendMessage(ChatColor.GREEN + "[调试] 加载完成");
                break;

            case "info":
                File regionsFile = new File(plugin.getDataFolder(), "regions.json");
                sender.sendMessage(ChatColor.AQUA + "=== 调试信息 ===");
                sender.sendMessage(ChatColor.WHITE + "内存中区域数量: " + plugin.getRegionManager().getAllRegions().size());
                sender.sendMessage(ChatColor.WHITE + "数据文件夹: " + plugin.getDataFolder().getAbsolutePath());
                sender.sendMessage(ChatColor.WHITE + "regions.json 存在: " + regionsFile.exists());
                if (regionsFile.exists()) {
                    sender.sendMessage(ChatColor.WHITE + "文件大小: " + regionsFile.length() + " bytes");
                    sender.sendMessage(ChatColor.WHITE + "文件可读: " + regionsFile.canRead());
                    sender.sendMessage(ChatColor.WHITE + "文件可写: " + regionsFile.canWrite());
                }
                break;

            default:
                sender.sendMessage(ChatColor.RED + "未知的调试子命令: " + subAction);
                break;
        }

        return true;
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(ChatColor.GOLD + "=== Sumireko 命令帮助 ===");
        sender.sendMessage(ChatColor.YELLOW + "/airegion tool" + ChatColor.WHITE + " - 获取区域选择工具");
        sender.sendMessage(ChatColor.YELLOW + "/airegion set <名称>" + ChatColor.WHITE + " - 创建区域");
        sender.sendMessage(ChatColor.YELLOW + "/airegion bind <名称> <问题>" + ChatColor.WHITE + " - 绑定区域问题");
        sender.sendMessage(ChatColor.YELLOW + "/airegion list [detailed]" + ChatColor.WHITE + " - 列出所有区域");
        sender.sendMessage(ChatColor.YELLOW + "/airegion info <名称>" + ChatColor.WHITE + " - 查看区域详情");
        sender.sendMessage(ChatColor.YELLOW + "/airegion remove <名称>" + ChatColor.WHITE + " - 删除区域");
        sender.sendMessage(ChatColor.YELLOW + "/airegion export" + ChatColor.WHITE + " - 导出区域数据");
        sender.sendMessage(ChatColor.YELLOW + "/airegion reload" + ChatColor.WHITE + " - 重载配置");
        sender.sendMessage(ChatColor.YELLOW + "/airegion test" + ChatColor.WHITE + " - 测试 AI 连接");
        sender.sendMessage(ChatColor.YELLOW + "/airegion cooldown <info|clear>" + ChatColor.WHITE + " - 管理区域冷却");
        sender.sendMessage(ChatColor.YELLOW + "/airegion camera <give|info|clear>" + ChatColor.WHITE + " - 管理相机功能");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            return subcommands.stream()
                    .filter(sub -> sub.toLowerCase().startsWith(args[0].toLowerCase()))
                    .collect(Collectors.toList());
        }

        if (args.length == 2) {
            String subcommand = args[0].toLowerCase();
            if (subcommand.equals("bind") || subcommand.equals("remove") ||
                    subcommand.equals("delete") || subcommand.equals("info")) {
                return plugin.getRegionManager().getAllRegions().stream()
                        .map(Region::getName)
                        .filter(name -> name.toLowerCase().startsWith(args[1].toLowerCase()))
                        .collect(Collectors.toList());
            }

            if (subcommand.equals("list")) {
                return Arrays.asList("detailed");
            }

            if (subcommand.equals("cooldown")) {
                return Arrays.asList("info", "clear");
            }

            if (subcommand.equals("camera")) {
                return Arrays.asList("give", "info", "clear");
            }
        }

        if (args.length == 3) {
            if (args[0].equalsIgnoreCase("cooldown") && args[1].equalsIgnoreCase("clear")) {
                return Arrays.asList("player", "region");
            }

            if (args[0].equalsIgnoreCase("camera")) {
                return null; // 返回在线玩家列表
            }
        }

        return new ArrayList<>();
    }
}