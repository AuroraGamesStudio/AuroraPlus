package com.aurora.studio.plus.party;

import com.aurora.studio.plus.AuroraPlusPlugin;
import com.aurora.studio.plus.data.SocialStore;
import com.aurora.studio.plus.model.Party;
import com.aurora.studio.plus.model.PartyMember;
import com.aurora.studio.plus.model.Stock;
import com.aurora.studio.plus.service.StockService;
import com.aurora.studio.plus.util.Msg;
import com.aurora.studio.plus.util.Players;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 组队系统：队伍管理、队伍聊天、组队博彩、组队买股。
 * 与金融系统里的“贷款团队”是两套独立的东西。
 */
public final class PartyService {

    public static final Map<String, String> GAMES = new LinkedHashMap<>();

    static {
        GAMES.put("dice", "骰子王");
        GAMES.put("roulette", "轮盘赌");
        GAMES.put("coin", "猜硬币");
        GAMES.put("slots", "老虎机");
        GAMES.put("blackjack", "二十一点");
        GAMES.put("baccarat", "百家乐");
        GAMES.put("wheel", "幸运转盘");
        GAMES.put("horse", "赛马");
        GAMES.put("poker", "德州扑克");
        GAMES.put("crash", "崩盘挑战");
    }

    private record Bet(long partyId, String game, double amount, Set<UUID> participants, long endsAt) {
    }

    private final AuroraPlusPlugin plugin;
    private final SocialStore store;
    private final Msg msg;
    private final Random random = new Random();
    private final Map<Long, Bet> bets = new ConcurrentHashMap<>();

    public PartyService(AuroraPlusPlugin plugin) {
        this.plugin = plugin;
        this.store = plugin.social();
        this.msg = plugin.msg();
    }

    public int maxMembers() {
        return plugin.getConfig().getInt("party.max-members", 20);
    }

    public int inviteMinutes() {
        return plugin.getConfig().getInt("party.invite-expire-minutes", 10);
    }

    public double houseEdge() {
        return plugin.getConfig().getDouble("party.gamble.house-edge", 0.05D);
    }

    public Party partyOf(UUID uuid) {
        return store.partyOfMember(uuid);
    }

    public List<PartyMember> members(Party party) {
        return store.partyMembers(party.id);
    }

    public boolean create(Player player, String name) {
        if (name == null || name.length() < 2 || name.length() > 16) {
            msg.send(player, "&c队伍名需要 2~16 个字符。");
            return false;
        }
        if (partyOf(player.getUniqueId()) != null) {
            msg.send(player, "&c你已经在队伍里了，先 &f/party leave &c退出。");
            return false;
        }
        if (store.partyByName(name) != null) {
            msg.send(player, "&c队伍名 &f" + name + " &c已被占用。");
            return false;
        }
        Party party = new Party(name, player.getUniqueId(), player.getName());
        long id = store.createParty(party);
        if (id <= 0) {
            msg.send(player, "&c创建失败，请稍后再试。");
            return false;
        }
        store.addPartyMember(id, player.getUniqueId(), player.getName(), "OWNER");
        msg.send(player, "&a队伍 &e" + name + " &a创建成功，编号 #" + id + "。用 &f/party invite <玩家> &a拉人。");
        return true;
    }

    public boolean invite(Player owner, String targetName) {
        Party party = partyOf(owner.getUniqueId());
        if (party == null) {
            msg.send(owner, "&c你还没有队伍，先 &f/party create <名字>&c。");
            return false;
        }
        if (!party.owner.equals(owner.getUniqueId())) {
            msg.send(owner, "&c只有队长能邀请人。");
            return false;
        }
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(owner, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (target.getUniqueId().equals(owner.getUniqueId())) {
            msg.send(owner, "&c不能邀请自己。");
            return false;
        }
        if (partyOf(target.getUniqueId()) != null) {
            msg.send(owner, "&e" + Players.name(target) + " 已经在别的队伍里。");
            return false;
        }
        if (members(party).size() >= maxMembers()) {
            msg.send(owner, "&c队伍已满（" + maxMembers() + " 人）。");
            return false;
        }
        store.addPartyInvite(party.id, target.getUniqueId(), Players.name(target));
        msg.send(owner, "&a已邀请 &f" + Players.name(target) + "&a。");
        if (target.isOnline() && target.getPlayer() != null) {
            msg.send(target.getPlayer(), "&e" + owner.getName() + " 邀请你加入队伍 &f" + party.name
                    + "&e，输入 &f/party accept " + party.name + " &e接受。");
        }
        return true;
    }

    public List<String[]> invites(Player player) {
        List<String[]> result = new ArrayList<>();
        long expire = inviteMinutes() * 60000L;
        for (String[] row : store.partyInvites(player.getUniqueId())) {
            long partyId = Long.parseLong(row[0]);
            long createdAt = Long.parseLong(row[1]);
            if (System.currentTimeMillis() - createdAt > expire) {
                store.deletePartyInvite(partyId, player.getUniqueId());
                continue;
            }
            Party party = store.findParty(partyId);
            if (party == null) {
                continue;
            }
            result.add(new String[]{String.valueOf(partyId), party.name, party.ownerName});
        }
        return result;
    }

    public boolean accept(Player player, String partyName) {
        Party party = store.partyByName(partyName);
        if (party == null) {
            msg.send(player, "&c找不到队伍 &f" + partyName + "。");
            return false;
        }
        boolean invited = false;
        for (String[] row : store.partyInvites(player.getUniqueId())) {
            if (Long.parseLong(row[0]) == party.id) {
                invited = true;
                break;
            }
        }
        if (!invited) {
            msg.send(player, "&c你没有收到 &f" + partyName + " &c的邀请。");
            return false;
        }
        if (partyOf(player.getUniqueId()) != null) {
            msg.send(player, "&c你已经在队伍里了，先退出。");
            return false;
        }
        if (members(party).size() >= maxMembers()) {
            msg.send(player, "&c该队伍已满。");
            return false;
        }
        store.addPartyMember(party.id, player.getUniqueId(), player.getName(), "MEMBER");
        store.clearPartyInvites(player.getUniqueId());
        broadcast(party, "&a" + player.getName() + " 加入了队伍。");
        return true;
    }

    public boolean leave(Player player) {
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            msg.send(player, "&c你不在任何队伍里。");
            return false;
        }
        store.removePartyMember(player.getUniqueId());
        if (party.owner.equals(player.getUniqueId())) {
            List<PartyMember> remaining = store.partyMembers(party.id);
            if (remaining.isEmpty()) {
                store.deleteParty(party.id);
                msg.send(player, "&7队伍 &f" + party.name + " &7已解散。");
            } else {
                PartyMember next = remaining.get(0);
                store.setPartyOwner(party.id, next.uuid, next.name);
                store.setPartyMemberRole(next.uuid, "OWNER");
                broadcast(party, "&e队长离开了队伍，&f" + next.name + " &e接任队长。");
            }
        } else {
            broadcast(party, "&7" + player.getName() + " 离开了队伍。");
        }
        msg.send(player, "&7你已退出队伍 &f" + party.name + "&7。");
        return true;
    }

    public boolean kick(Player owner, String targetName) {
        Party party = partyOf(owner.getUniqueId());
        if (party == null || !party.owner.equals(owner.getUniqueId())) {
            msg.send(owner, "&c只有队长能踢人。");
            return false;
        }
        OfflinePlayer target = Players.resolve(targetName);
        if (target == null) {
            msg.send(owner, "&c找不到玩家 &f" + targetName + "。");
            return false;
        }
        if (target.getUniqueId().equals(owner.getUniqueId())) {
            msg.send(owner, "&c不能踢自己，解散请用 &f/party disband&c。");
            return false;
        }
        store.removePartyMember(target.getUniqueId());
        broadcast(party, "&c" + Players.name(target) + " 被队长移出队伍。");
        return true;
    }

    public boolean disband(Player owner) {
        Party party = partyOf(owner.getUniqueId());
        if (party == null) {
            msg.send(owner, "&c你不在任何队伍里。");
            return false;
        }
        if (!party.owner.equals(owner.getUniqueId())) {
            msg.send(owner, "&c只有队长能解散队伍。");
            return false;
        }
        broadcast(party, "&c队伍 &f" + party.name + " &c已解散。");
        store.deleteParty(party.id);
        bets.remove(party.id);
        msg.send(owner, "&7队伍已解散。");
        return true;
    }

    public void broadcast(Party party, String text) {
        for (PartyMember member : store.partyMembers(party.id)) {
            Player online = Bukkit.getPlayer(member.uuid);
            if (online != null) {
                msg.send(online, text);
            }
        }
    }

    public boolean chat(Player player, String text) {
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            msg.send(player, "&c你不在任何队伍里。");
            return false;
        }
        if (text == null || text.isBlank()) {
            msg.send(player, "&c消息不能为空。");
            return false;
        }
        String clean = text.length() > 200 ? text.substring(0, 200) : text;
        for (PartyMember member : store.partyMembers(party.id)) {
            Player online = Bukkit.getPlayer(member.uuid);
            if (online != null) {
                msg.raw(online, "&8[&b队伍&8] &e" + player.getName() + "&7: &f" + clean);
            }
        }
        return true;
    }

    // ------------------------------------------------------------------
    // 组队博彩
    // ------------------------------------------------------------------

    public String gameName(String key) {
        return GAMES.getOrDefault(key.toLowerCase(Locale.ROOT), null);
    }

    public boolean startBet(Player player, String game, double bet) {
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            msg.send(player, "&c你不在任何队伍里。");
            return false;
        }
        if (!party.owner.equals(player.getUniqueId())) {
            msg.send(player, "&c只有队长能发起组队博彩。");
            return false;
        }
        String gameName = gameName(game);
        if (gameName == null) {
            msg.send(player, "&c未知玩法，可选：&f" + String.join("/", GAMES.keySet()));
            return false;
        }
        double min = plugin.getConfig().getDouble("party.gamble.min-bet", 10D);
        double max = plugin.getConfig().getDouble("party.gamble.max-bet", 100000D);
        if (bet < min || bet > max) {
            msg.send(player, "&c下注范围 &e" + msg.money(min) + " ~ " + msg.money(max) + "&c。");
            return false;
        }
        if (bets.containsKey(party.id)) {
            msg.send(player, "&c当前已有一场组队博彩进行中，等它结算。");
            return false;
        }
        int seconds = plugin.getConfig().getInt("party.gamble.join-seconds", 30);
        if (!plugin.economy().has(player.getUniqueId(), bet)) {
            msg.send(player, "&c你的余额不足以下注 &e" + msg.money(bet) + "&c。");
            return false;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), bet)) {
            msg.send(player, "&c下注扣款失败。");
            return false;
        }
        java.util.Set<UUID> participants = java.util.Collections.synchronizedSet(new LinkedHashSet<>());
        participants.add(player.getUniqueId());
        Bet partyBet = new Bet(party.id, gameName, bet, participants,
                System.currentTimeMillis() + seconds * 1000L);
        bets.put(party.id, partyBet);
        broadcast(party, "&6[组队博彩] &e" + party.name + " 开始 &f" + gameName + "&e，每人下注 &f"
                + msg.money(bet) + "&e，队长已自动下注，&f" + seconds
                + " 秒内输入 &f/party bet &e参与，赢家通吃（抽水 "
                + String.format(Locale.ROOT, "%.0f%%", houseEdge() * 100) + "）。");
        return true;
    }

    public boolean joinBet(Player player) {
        Party party = partyOf(player.getUniqueId());
        if (party == null) {
            msg.send(player, "&c你不在任何队伍里。");
            return false;
        }
        Bet bet = bets.get(party.id);
        if (bet == null) {
            msg.send(player, "&7当前没有进行中的组队博彩。");
            return false;
        }
        if (System.currentTimeMillis() > bet.endsAt()) {
            msg.send(player, "&7这一轮已经截止下注了。");
            return false;
        }
        if (bet.participants().contains(player.getUniqueId())) {
            msg.send(player, "&e你已经下过注了。");
            return false;
        }
        if (!plugin.economy().has(player.getUniqueId(), bet.amount())) {
            msg.send(player, "&c余额不足，需要 &e" + msg.money(bet.amount()) + "&c。");
            return false;
        }
        if (!plugin.economy().withdraw(player.getUniqueId(), bet.amount())) {
            msg.send(player, "&c扣款失败。");
            return false;
        }
        bet.participants().add(player.getUniqueId());
        broadcast(party, "&e" + player.getName() + " 已下注 &f" + msg.money(bet.amount()) + "&e，当前 "
                + bet.participants().size() + " 人参与。");
        return true;
    }

    public void tick() {
        long now = System.currentTimeMillis();
        for (Map.Entry<Long, Bet> entry : new ArrayList<>(bets.entrySet())) {
            Bet bet = entry.getValue();
            if (now < bet.endsAt()) {
                continue;
            }
            bets.remove(entry.getKey());
            resolve(entry.getKey(), bet);
        }
    }

    private void resolve(long partyId, Bet bet) {
        Party party = store.findParty(partyId);
        if (party == null) {
            for (UUID uuid : bet.participants()) {
                plugin.economy().deposit(uuid, bet.amount());
            }
            return;
        }
        List<UUID> players = new ArrayList<>(bet.participants());
        if (players.size() < 2) {
            for (UUID uuid : players) {
                plugin.economy().deposit(uuid, bet.amount());
            }
            broadcast(party, "&7参与人数不足 2 人，&f" + bet.game() + " &7已取消，下注全部退回。");
            return;
        }
        UUID winner = players.get(random.nextInt(players.size()));
        double pool = bet.amount() * players.size();
        double payout = Math.round(pool * (1 - houseEdge()) * 100D) / 100D;
        plugin.economy().deposit(winner, payout);
        String winnerName = Bukkit.getOfflinePlayer(winner).getName();
        String flavor = flavor(bet.game());
        broadcast(party, "&6[组队博彩] &f" + bet.game() + " &7开奖：" + flavor);
        broadcast(party, "&a赢家 &f" + winnerName + " &a独得 &e" + msg.money(payout)
                + " &7（奖池 " + msg.money(pool) + "，抽水 " + msg.money(pool - payout) + "）");
    }

    private String flavor(String game) {
        return switch (game) {
            case "骰子王" -> "骰子点数 " + (random.nextInt(6) + 1) + " + " + (random.nextInt(6) + 1);
            case "轮盘赌" -> "小球停在 " + random.nextInt(37) + " 号";
            case "猜硬币" -> random.nextBoolean() ? "正面" : "反面";
            case "老虎机" -> "滚出 " + (random.nextInt(9) + 1) + "-" + (random.nextInt(9) + 1)
                    + "-" + (random.nextInt(9) + 1);
            case "二十一点" -> "庄家爆牌，闲家 " + (random.nextInt(6) + 16) + " 点";
            case "百家乐" -> random.nextBoolean() ? "闲赢" : "庄赢";
            case "幸运转盘" -> "指针停在 " + (random.nextInt(12) + 1) + " 号格";
            case "赛马" -> "第 " + (random.nextInt(8) + 1) + " 号马率先冲线";
            case "德州扑克" -> "河牌开出后摊牌决胜";
            default -> "行情在最后一秒崩盘";
        };
    }

    public boolean betRunning(UUID uuid) {
        Party party = partyOf(uuid);
        return party != null && bets.containsKey(party.id);
    }

    public double currentBet(UUID uuid) {
        Party party = partyOf(uuid);
        if (party == null) {
            return 0;
        }
        Bet bet = bets.get(party.id);
        return bet == null ? 0 : bet.amount();
    }

    // ------------------------------------------------------------------
    // 组队买股
    // ------------------------------------------------------------------

    /** 队伍成员同时按同样数量买卖同一只股票，各自扣自己的钱、各自持仓。 */
    public boolean groupStock(Player actor, String side, String symbol, long shares) {
        Party party = partyOf(actor.getUniqueId());
        if (party == null) {
            msg.send(actor, "&c你不在任何队伍里。");
            return false;
        }
        if (shares <= 0) {
            msg.send(actor, "&c数量必须大于 0。");
            return false;
        }
        Stock stock = plugin.stocks().get(symbol);
        if (stock == null) {
            msg.send(actor, "&c没有这只股票：&f" + symbol);
            return false;
        }
        boolean buy = side.equalsIgnoreCase("buy") || side.equalsIgnoreCase("买");
        int success = 0;
        List<String> failed = new ArrayList<>();
        for (PartyMember member : store.partyMembers(party.id)) {
            Player online = Bukkit.getPlayer(member.uuid);
            if (online == null) {
                continue;
            }
            boolean ok;
            if (buy) {
                ok = plugin.stocks().buy(online, stock.symbol(), shares)
                        == StockService.BuyResult.SUCCESS;
            } else {
                ok = plugin.stocks().sell(online, stock.symbol(), shares)
                        == StockService.SellResult.SUCCESS;
            }
            if (ok) {
                success++;
            } else {
                failed.add(member.name);
            }
        }
        String action = buy ? "买入" : "卖出";
        if (success > 0) {
            broadcast(party, "&6[组队股市] &e" + actor.getName() + " 带队" + action + " &f"
                    + stock.symbol() + " &e×" + shares + "，成功 &a" + success + " 人"
                    + (failed.isEmpty() ? "" : "&7，失败：" + String.join("、", failed)));
        } else {
            msg.send(actor, "&c没有人成功" + action + "（可能余额或持仓不足）。");
        }
        return success > 0;
    }

    public List<PartyMember> onlineMembers(Party party) {
        List<PartyMember> result = new ArrayList<>();
        for (PartyMember member : store.partyMembers(party.id)) {
            if (Bukkit.getPlayer(member.uuid) != null) {
                result.add(member);
            }
        }
        return result;
    }

    public String memberNames(Party party) {
        StringBuilder builder = new StringBuilder();
        for (PartyMember member : store.partyMembers(party.id)) {
            if (builder.length() > 0) {
                builder.append("&7, &f");
            }
            builder.append(member.name).append(member.role.equals("OWNER") ? "&6[队长]&r" : "");
        }
        return builder.toString();
    }
}
