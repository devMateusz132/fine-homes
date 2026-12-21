package pl.finehomes.message;

/** Klucze wiadomości z messages.yml. Test jednostkowy pilnuje, by każdy klucz istniał w pliku. */
public enum MessageKey {

    // Ogólne
    NO_PERMISSION("general.no-permission"),
    PLAYERS_ONLY("general.players-only"),
    PLAYER_NOT_FOUND("general.player-not-found"),
    STORAGE_ERROR("general.storage-error"),
    BUSY("general.busy"),
    INTERNAL_ERROR("general.internal-error"),

    // Składnia komend
    USAGE_SETHOME("usage.sethome"),
    USAGE_DELHOME("usage.delhome"),
    USAGE_HOME("usage.home"),
    USAGE_RENHOME("usage.renhome"),
    USAGE_HOMES("usage.homes"),
    USAGE_SHAREHOME("usage.sharehome"),
    USAGE_UNSHAREHOME("usage.unsharehome"),
    USAGE_FINEHOMES("usage.finehomes"),
    USAGE_HOMEDESC("usage.homedesc"),

    // Nazwy domów
    NAME_TOO_SHORT("name.too-short"),
    NAME_TOO_LONG("name.too-long"),
    NAME_INVALID("name.invalid"),

    // /sethome
    SETHOME_SUCCESS("sethome.success"),
    SETHOME_NAME_TAKEN("sethome.name-taken"),
    SETHOME_LIMIT_REACHED("sethome.limit-reached"),
    SETHOME_DISABLED("sethome.disabled"),
    SETHOME_WORLD_BLOCKED("sethome.world-blocked"),

    // Wskazywanie domu
    HOME_NOT_FOUND("home.not-found"),
    HOME_AMBIGUOUS("home.ambiguous"),
    HOME_AMBIGUOUS_OPTION("home.ambiguous-option"),
    HOME_AMBIGUOUS_SEPARATOR("home.ambiguous-separator"),
    HOME_UNKNOWN_OWNER("home.unknown-owner"),
    HOME_NOT_OWNER("home.not-owner"),
    HOME_NO_HOMES("home.no-homes"),

    // /delhome
    DELHOME_SUCCESS("delhome.success"),
    DELHOME_SUCCESS_WITH_SHARES("delhome.success-with-shares"),
    DELHOME_SUCCESS_OTHER("delhome.success-other"),
    DELHOME_CONFIRM("delhome.confirm"),
    DELHOME_CONFIRM_BUTTON("delhome.confirm-button"),
    DELHOME_CONFIRM_HOVER("delhome.confirm-hover"),

    // /renhome
    RENAME_SUCCESS("renhome.success"),
    RENAME_SAME("renhome.same-name"),
    RENAME_TAKEN("renhome.name-taken"),

    // /homedesc
    DESCRIPTION_SUCCESS("homedesc.success"),
    DESCRIPTION_CLEARED("homedesc.cleared"),
    DESCRIPTION_SAME("homedesc.same"),
    DESCRIPTION_TOO_LONG("homedesc.too-long"),
    DESCRIPTION_INVALID("homedesc.invalid"),
    DESCRIPTION_SHOW("homedesc.show"),
    DESCRIPTION_NONE("homedesc.none"),

    // Teleportacja
    TELEPORT_WARMUP("teleport.warmup"),
    TELEPORT_ACTIONBAR("teleport.action-bar"),
    TELEPORT_BOSSBAR("teleport.boss-bar"),
    TELEPORT_SUCCESS("teleport.success"),
    TELEPORT_SUCCESS_SHARED("teleport.success-shared"),
    TELEPORT_CANCELLED_MOVE("teleport.cancelled-move"),
    TELEPORT_CANCELLED_DAMAGE("teleport.cancelled-damage"),
    TELEPORT_CANCELLED_OTHER("teleport.cancelled-other"),
    TELEPORT_COOLDOWN("teleport.cooldown"),
    TELEPORT_ALREADY("teleport.already-teleporting"),
    TELEPORT_WORLD_MISSING("teleport.world-missing"),
    TELEPORT_WORLD_BLOCKED("teleport.world-blocked"),
    TELEPORT_UNSAFE("teleport.unsafe"),
    TELEPORT_FAILED("teleport.failed"),
    TELEPORT_HOME_GONE("teleport.home-gone"),
    TELEPORT_NO_ACCESS("teleport.no-access"),

    // /homes
    HOMES_HEADER("homes.header"),
    HOMES_HEADER_OTHER("homes.header-other"),
    HOMES_EMPTY("homes.empty"),
    HOMES_EMPTY_OTHER("homes.empty-other"),
    HOMES_ENTRY("homes.entry"),
    HOMES_ENTRY_SHARED("homes.entry-shared"),
    HOMES_ENTRY_SHARED_COUNT("homes.entry-shared-count"),
    HOMES_SHARED_HEADER("homes.shared-header"),
    HOMES_SHARED_HEADER_OTHER("homes.shared-header-other"),
    HOMES_SHARED_ENTRY("homes.shared-entry"),
    HOMES_SHARED_ENTRY_NO_OWNER("homes.shared-entry-no-owner"),
    HOMES_RECIPIENTS_SUFFIX("homes.recipients-suffix"),
    HOMES_HOME_NAME("homes.home-name"),
    HOMES_HOVER("homes.hover"),
    HOMES_HOVER_NO_TELEPORT("homes.hover-no-teleport"),
    HOMES_HOVER_DESCRIPTION("homes.hover-description"),
    HOMES_WORLD_UNAVAILABLE("homes.world-unavailable"),
    HOMES_RECIPIENT("homes.recipient"),
    HOMES_RECIPIENT_SEPARATOR("homes.recipient-separator"),
    HOMES_RECIPIENTS_MORE("homes.recipients-more"),
    HOMES_UNLIMITED("homes.unlimited"),
    HOMES_LIMIT_UNKNOWN("homes.limit-unknown"),
    HOMES_HINT("homes.hint"),

    // /sharehome
    SHARE_SUCCESS("share.success"),
    SHARE_TARGET_NOTIFY("share.target-notify"),
    SHARE_ALREADY("share.already-shared"),
    SHARE_SELF("share.self"),
    SHARE_LIMIT("share.limit"),
    SHARE_DISABLED("share.disabled"),
    SHARE_OFFLINE_DISABLED("share.offline-disabled"),

    // /unsharehome
    UNSHARE_SUCCESS("unshare.success"),
    UNSHARE_TARGET_NOTIFY("unshare.target-notify"),
    UNSHARE_NOT_SHARED("unshare.not-shared"),

    // /finehomes
    RELOAD_SUCCESS("admin.reload-success"),
    RELOAD_WARNINGS("admin.reload-warnings"),
    RELOAD_FAILED("admin.reload-failed"),
    BACKUP_STARTED("admin.backup-started"),
    BACKUP_SUCCESS("admin.backup-success"),
    BACKUP_FAILED("admin.backup-failed"),
    HELP("admin.help"),

    // GUI
    GUI_DISABLED("gui.disabled"),
    GUI_TITLE_HOMES("gui.title-homes"),
    GUI_TITLE_MANAGE("gui.title-manage"),
    GUI_TITLE_SHARES("gui.title-shares"),
    GUI_TITLE_CONFIRM("gui.title-confirm"),
    GUI_OWN_NAME("gui.own-home.name"),
    GUI_OWN_LORE("gui.own-home.lore"),
    GUI_OWN_RECIPIENTS("gui.own-home.recipients"),
    GUI_OWN_ACTIONS("gui.own-home.actions"),
    GUI_SHARED_NAME("gui.shared-home.name"),
    GUI_SHARED_LORE("gui.shared-home.lore"),
    GUI_SHARED_ACTIONS("gui.shared-home.actions"),
    GUI_UNAVAILABLE_LORE("gui.unavailable-world"),
    GUI_DESCRIPTION_LORE("gui.description"),
    GUI_EMPTY_NAME("gui.empty.name"),
    GUI_EMPTY_LORE("gui.empty.lore"),
    GUI_PREVIOUS("gui.previous-page"),
    GUI_NEXT("gui.next-page"),
    GUI_CLOSE("gui.close"),
    GUI_BACK("gui.back"),
    GUI_INFO_NAME("gui.info.name"),
    GUI_INFO_LORE("gui.info.lore"),
    GUI_MANAGE_TELEPORT("gui.manage.teleport"),
    GUI_MANAGE_RENAME("gui.manage.rename"),
    GUI_MANAGE_DESCRIPTION("gui.manage.description"),
    GUI_MANAGE_DESCRIPTION_LORE("gui.manage.description-lore"),
    GUI_MANAGE_DESCRIPTION_NONE("gui.manage.description-none"),
    GUI_MANAGE_SHARE("gui.manage.share"),
    GUI_MANAGE_SHARES("gui.manage.shares"),
    GUI_MANAGE_SHARES_LORE("gui.manage.shares-lore"),
    GUI_MANAGE_DELETE("gui.manage.delete"),
    GUI_CONFIRM_YES("gui.confirm.accept"),
    GUI_CONFIRM_NO("gui.confirm.cancel"),
    GUI_SHARE_ENTRY_NAME("gui.share-entry.name"),
    GUI_SHARE_ENTRY_LORE("gui.share-entry.lore"),
    GUI_SHARES_EMPTY("gui.shares-empty"),
    GUI_RENAME_INPUT("gui.rename-input"),
    GUI_SHARE_INPUT("gui.share-input"),
    GUI_DESCRIPTION_INPUT("gui.description-input"),
    GUI_INPUT_CANCELLED("gui.input-cancelled"),
    GUI_INPUT_EXPIRED("gui.input-expired");

    private final String path;

    MessageKey(String path) {
        this.path = path;
    }

    public String path() {
        return path;
    }
}
