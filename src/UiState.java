package io.github.krotname.splittimezone;

import java.util.*;

/** Pure UI state model: maps service codes and snapshots into consistent tone, text and actions. */
final class UiState {
    enum Tone { ACTIVE, IDLE_HOME, WORKING, PAUSED, ATTENTION, OFF }
    enum Fix { NONE, PAIR, RULES, SERVICE, RETRY, CHECK_STATUS }

    static final Set<String> VALID_ZONES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(TimeZone.getAvailableIDs())));

    static final class Snapshot {
        final String phase, zone, lastState, lastFailure;
        final int activeTabs, cycles, requests, retry, lastApplied, lastWaiting;
        final long lastScanAgeSec, checkedAgeSec;

        Snapshot(String phase, String zone, int activeTabs, int cycles, int requests, int retry,
                 long lastScanAgeSec, long checkedAgeSec, String lastState, int lastApplied,
                 int lastWaiting, String lastFailure) {
            this.phase = phase == null ? "" : phase;
            this.zone = zone == null ? "" : zone;
            this.activeTabs = activeTabs;
            this.cycles = cycles;
            this.requests = requests;
            this.retry = retry;
            this.lastScanAgeSec = lastScanAgeSec;
            this.checkedAgeSec = checkedAgeSec;
            this.lastState = lastState == null ? "" : lastState;
            this.lastApplied = lastApplied;
            this.lastWaiting = lastWaiting;
            this.lastFailure = lastFailure == null ? "" : lastFailure;
        }
    }

    static final class ViewModel {
        final Tone tone;
        final String headline;
        final String subtitle;
        final String problemLabel;
        final Fix fix;
        final boolean running;
        final Boolean rootActiveSync;
        final String activeZone;
        final String diagSummary;
        final String detailBody;
        final int activeTabs, cycles, requests, retry;

        ViewModel(Tone tone, String headline, String subtitle, String problemLabel, Fix fix,
                  boolean running, Boolean rootActiveSync, String activeZone,
                  String diagSummary, String detailBody,
                  int activeTabs, int cycles, int requests, int retry) {
            this.tone = tone;
            this.headline = headline;
            this.subtitle = subtitle;
            this.problemLabel = problemLabel;
            this.fix = fix;
            this.running = running;
            this.rootActiveSync = rootActiveSync;
            this.activeZone = activeZone;
            this.diagSummary = diagSummary;
            this.detailBody = detailBody;
            this.activeTabs = activeTabs;
            this.cycles = cycles;
            this.requests = requests;
            this.retry = retry;
        }
    }

    static final class DomainStats {
        final int count;
        final boolean valid;
        final boolean empty;
        final String message;

        DomainStats(int count, boolean valid, boolean empty, String message) {
            this.count = count;
            this.valid = valid;
            this.empty = empty;
            this.message = message;
        }
    }

    private static String tr(boolean ru, String en, String other) { return ru ? other : en; }

    static boolean isValidTimeZone(String zone) {
        return zone != null && !zone.isEmpty() && VALID_ZONES.contains(zone);
    }

    static String pluralDomains(int n, boolean ru) {
        if (!ru) return n == 1 ? "1 domain" : n + " domains";
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        if (mod100 >= 11 && mod100 <= 14) return n + " доменов";
        if (mod10 == 1) return n + " домен";
        if (mod10 >= 2 && mod10 <= 4) return n + " домена";
        return n + " доменов";
    }

    static String pluralTabs(int n, boolean ru) {
        if (!ru) return n == 1 ? "1 tab" : n + " tabs";
        int mod100 = Math.abs(n) % 100;
        int mod10 = mod100 % 10;
        if (mod100 >= 11 && mod100 <= 14) return n + " вкладок";
        if (mod10 == 1) return n + " вкладка";
        if (mod10 >= 2 && mod10 <= 4) return n + " вкладки";
        return n + " вкладок";
    }

    static String formatAge(long seconds, boolean ru) {
        if (seconds < 0) return "";
        if (seconds < 5) return tr(ru, "just now", "только что");
        if (seconds < 60) return seconds + tr(ru, " s ago", " с назад");
        long mins = seconds / 60;
        if (mins < 60) return mins + tr(ru, " m ago", " мин назад");
        long hours = mins / 60;
        return hours + tr(ru, " h ago", " ч назад");
    }

    static DomainStats inspectDomains(String raw, boolean ru) {
        if (raw == null || raw.trim().isEmpty()) {
            return new DomainStats(0, false, true, tr(ru, "No domains", "Нет доменов"));
        }
        try {
            List<String> list = Domains.parse(raw);
            return new DomainStats(list.size(), true, false, pluralDomains(list.size(), ru));
        } catch (IllegalArgumentException ex) {
            String reason = "length".equals(ex.getMessage())
                    ? tr(ru, "List is too long (max 8192 chars)", "Список слишком длинный (макс. 8192 символа)")
                    : tr(ru, "Enter hostnames only, one per line", "Введите только домены, по одному в строке");
            return new DomainStats(0, false, false, reason);
        }
    }

    static ViewModel fromCode(String rawValue, boolean rootMode, boolean ru, String deviceZone) {
        String value = rawValue == null ? "" : rawValue;
        String extra = "";
        int sep = value.indexOf(' ');
        if (value.startsWith("pair-error ") || value.startsWith("port ") || value.startsWith("observe ")) {
            extra = value.substring(sep + 1);
            value = value.substring(0, sep);
        }
        String baseDetail = tr(ru, "Android time zone", "Часовой пояс Android") + " · " + deviceZone;
        String detail = extra.isEmpty() ? baseDetail : baseDetail + "\n" + extra;
        String tapForDetails = tr(ru, "Open details", "Открыть отчёт");

        switch (value) {
            case "root-unavailable":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Root unavailable", "Нет доступа root"),
                        tr(ru, "Allow SplitTimeZone in Magisk or KernelSU.", "Разрешите SplitTimeZone в Magisk или KernelSU."),
                        tr(ru, "Check root access", "Проверьте права root"), Fix.SERVICE,
                        false, null, "", tapForDetails,
                        detail + tr(ru, "\nCheck access for SplitTimeZone in Magisk or KernelSU. Worker status is unknown.",
                                "\nПроверьте доступ SplitTimeZone в Magisk или KernelSU. Состояние службы неизвестно."),
                        0, 0, 0, 0);
            case "stop-first":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Stop active mode first", "Сначала остановите службу"),
                        tr(ru, "Turn off the running service before switching modes.", "Выключите текущий режим перед переключением."),
                        tr(ru, "Stop service first", "Остановите активный режим"), Fix.NONE,
                        true, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "paired":
                return new ViewModel(Tone.IDLE_HOME,
                        tr(ru, "Phone paired", "Сопряжение готово"),
                        tr(ru, "Now add domains and save this Wi-Fi.", "Теперь укажите домены и сохраните домашний Wi-Fi."),
                        tr(ru, "Open Rules", "Открыть правила"), Fix.RULES,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "pair-error":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Pairing failed", "Сопряжение не удалось"),
                        tr(ru, "Check the pairing port and request a new 6-digit code.", "Проверьте порт сопряжения и получите новый код."),
                        tr(ru, "Try pairing again", "Повторить сопряжение"), Fix.PAIR,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "connecting":
                return new ViewModel(Tone.WORKING,
                        tr(ru, "Connecting…", "Подключение…"),
                        tr(ru, "Looking for Wireless debugging on this phone.", "Поиск локальной беспроводной отладки."),
                        "", Fix.NONE, true, null, "",
                        tr(ru, "Connecting", "Подключение"), detail, 0, 0, 0, 0);
            case "starting":
                return new ViewModel(Tone.WORKING,
                        tr(ru, "Starting…", "Запуск…"),
                        tr(ru, "Preparing local Chrome time zone service.", "Запуск локальной службы часовых поясов."),
                        "", Fix.NONE, true, null, "",
                        tr(ru, "Starting", "Запуск"), detail, 0, 0, 0, 0);
            case "vpn":
                return new ViewModel(Tone.PAUSED,
                        tr(ru, "Paused · VPN active", "Пауза · включён VPN"),
                        tr(ru, "Service resumes when phone VPN is off on home Wi-Fi.", "Возобновится дома после отключения VPN на телефоне."),
                        "", Fix.NONE, true, null, "",
                        tr(ru, "Paused · VPN", "Пауза · VPN"), detail, 0, 0, 0, 0);
            case "away":
                return new ViewModel(Tone.PAUSED,
                        tr(ru, "Paused outside home Wi-Fi", "Пауза вне домашней сети"),
                        tr(ru, "Waiting for your saved home Wi-Fi network.", "Ожидает подключения к сохранённой домашней сети."),
                        "", Fix.NONE, true, null, "",
                        tr(ru, "Away from home", "Вне дома"), detail, 0, 0, 0, 0);
            case "port":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Wireless debugging not found", "Отладка не найдена"),
                        tr(ru, "Enable Wireless debugging or enter its port, then resume.", "Включите беспроводную отладку или укажите порт."),
                        tr(ru, "Check Service setup", "Настроить отладку"), Fix.SERVICE,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "observe":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Cannot monitor Chrome", "Нет связи с Chrome"),
                        tr(ru, "Open Chrome, verify debugging access and try again.", "Откройте Chrome, проверьте отладку и включите снова."),
                        tr(ru, "Try again", "Повторить запуск"), Fix.RETRY,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "disabled":
                return new ViewModel(Tone.OFF,
                        tr(ru, "Disabled", "Отключено"),
                        tr(ru, "Tap power to enable Chrome time zone rules.", "Нажмите кнопку, чтобы включить правила поясов Chrome."),
                        "", Fix.NONE, false, rootMode ? Boolean.FALSE : null, "",
                        tr(ru, "Service off", "Служба выключена"), detail, 0, 0, 0, 0);
            case "stopped":
                return new ViewModel(Tone.OFF,
                        tr(ru, "Stopped", "Остановлено"),
                        tr(ru, "Saved profile is ready. Tap power to resume.", "Сохранённый профиль готов. Нажмите кнопку для запуска."),
                        "", Fix.NONE, false, rootMode ? Boolean.FALSE : null, "",
                        tr(ru, "Service stopped", "Остановлена"), detail, 0, 0, 0, 0);
            case "managed":
                return new ViewModel(Tone.PAUSED,
                        tr(ru, "Managed rules", "Правила заданы отдельно"),
                        tr(ru, "Tap power to resume with the managed policy.", "Нажмите кнопку для запуска с внешним профилем."),
                        "", Fix.NONE, false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "empty":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Home Wi-Fi not set", "Сеть не сохранена"),
                        tr(ru, "Add proxied domains and save your home Wi-Fi first.", "Укажите домены и сохраните домашнюю сеть."),
                        tr(ru, "Set up Rules", "Настроить правила"), Fix.RULES,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "wifi":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Connect to home Wi-Fi", "Подключитесь к Wi-Fi"),
                        tr(ru, "Join your home Wi-Fi without VPN and try again.", "Подключитесь к домашнему Wi-Fi без VPN и повторите."),
                        tr(ru, "Check Rules", "К правилам"), Fix.RULES,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "timeout":
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "Request timed out", "Время ожидания истекло"),
                        tr(ru, "Refresh status before retrying the command.", "Обновите статус перед повторной попыткой."),
                        tr(ru, "Refresh status", "Обновить статус"), Fix.CHECK_STATUS,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            case "":
                return new ViewModel(Tone.OFF,
                        tr(ru, "Ready to check", "Проверьте статус"),
                        tr(ru, "Tap refresh or power to inspect the local service.", "Обновите статус или включите локальную службу."),
                        "", Fix.NONE, false, null, "", tapForDetails, detail, 0, 0, 0, 0);
            default:
                return new ViewModel(Tone.ATTENTION,
                        tr(ru, "No confirmation", "Нет подтверждения"),
                        tr(ru, "Check root access and Chrome, then refresh status.", "Проверьте права root, Chrome и обновите статус."),
                        tr(ru, "Refresh status", "Обновить статус"), Fix.CHECK_STATUS,
                        false, null, "", tapForDetails, detail, 0, 0, 0, 0);
        }
    }

    static ViewModel fromSnapshot(Snapshot s, boolean rootMode, boolean ru, String deviceZone) {
        Tone tone;
        String headline;
        String subtitle;
        switch (s.phase) {
            case "vpn":
                tone = Tone.PAUSED;
                headline = tr(ru, "Paused · VPN active", "Пауза · включён VPN");
                subtitle = tr(ru, "Will resume when phone VPN is off on home Wi-Fi.", "Возобновится дома без VPN на телефоне.");
                break;
            case "idle-away":
                tone = Tone.PAUSED;
                headline = tr(ru, "Paused outside home Wi-Fi", "Пауза вне домашней сети");
                subtitle = tr(ru, "Waiting for your saved home Wi-Fi network.", "Ждёт подключения к домашнему Wi-Fi.");
                break;
            case "idle-chrome":
                tone = Tone.IDLE_HOME;
                headline = tr(ru, "At home · waiting for Chrome", "Дома · ждёт Chrome");
                subtitle = tr(ru, "Active on home Wi-Fi. Open Chrome to apply rules.", "Служба готова. Откройте Chrome для применения правил.");
                break;
            case "running":
                tone = Tone.ACTIVE;
                headline = s.activeTabs > 0
                        ? tr(ru, "Active · ", "Работает · ") + pluralTabs(s.activeTabs, ru)
                        : tr(ru, "Active · Chrome open", "Работает · Chrome открыт");
                subtitle = tr(ru, "Applying exit time zone to matching Chrome tabs.", "Подменяет часовой пояс на выбранных вкладках Chrome.");
                break;
            case "waiting-zone":
                tone = Tone.WORKING;
                headline = tr(ru, "Verifying exit time zone", "Проверка пояса выхода");
                subtitle = tr(ru, "Confirming proxy exit IP before adjusting tabs.", "Подтверждаем внешний IP выхода перед заменой.");
                break;
            default:
                tone = Tone.IDLE_HOME;
                headline = tr(ru, "Waiting for Chrome", "Ожидание Chrome");
                subtitle = tr(ru, "Only while Chrome is visible on home Wi-Fi.", "Только в домашней сети, пока Chrome на экране.");
                break;
        }

        String validZone = isValidTimeZone(s.zone) ? s.zone : "";
        StringBuilder d = new StringBuilder();
        d.append(tr(ru, "Android time zone", "Часовой пояс Android")).append(" · ").append(deviceZone);
        if (s.lastScanAgeSec >= 0) {
            String summary;
            switch (s.lastState) {
                case "assigned":
                    summary = tr(ru, "Assigned to tabs", "Назначено вкладкам") + " · " + s.lastApplied;
                    break;
                case "retry":
                    summary = tr(ru, "Retry pending", "Ожидают повтора") + " · " + s.lastWaiting;
                    if (s.lastFailure.matches("[a-z]+-[A-Za-z0-9-]{1,48}")) summary += " · " + s.lastFailure;
                    break;
                case "unmatched":
                    summary = tr(ru, "No matching tabs", "Нет подходящих вкладок");
                    break;
                case "waiting-chrome":
                    summary = tr(ru, "Chrome unavailable", "Нет связи с Chrome");
                    break;
                case "scanning":
                    summary = tr(ru, "Checking tabs", "Проверка вкладок");
                    break;
                default:
                    summary = tr(ru, "Exit unconfirmed", "Выход не подтверждён");
                    break;
            }
            d.append(tr(ru, "\nLast scan · ", "\nПоследняя проверка · ")).append(formatAge(s.lastScanAgeSec, ru))
                    .append("\n").append(summary)
                    .append(tr(ru, "\nPage time not independently verified", "\nВремя на странице отдельно не проверено"));
        }
        if (s.checkedAgeSec >= 0) {
            d.append(tr(ru, "\nExit check · ", "\nПроверка выхода · ")).append(formatAge(s.checkedAgeSec, ru));
        }
        if (!validZone.isEmpty()) {
            d.append(tr(ru, "\nLast exit · ", "\nПоследний выход · ")).append(validZone);
        }
        d.append(tr(ru, "\nTab scans · ", "\nПроверки вкладок · ")).append(s.cycles)
                .append(tr(ru, "\nExit checks · ", "\nПроверки выхода · ")).append(s.requests);
        if (s.retry > 0) {
            d.append(tr(ru, "\nPending tabs · ", "\nВкладки в ожидании · ")).append(s.retry);
        }

        String diagSummary = s.retry > 0
                ? tr(ru, "Retry: ", "Повтор: ") + s.retry + " · " + s.cycles
                : s.cycles + " · " + s.requests + tr(ru, " exits", " вых.");

        return new ViewModel(tone, headline, subtitle, "", Fix.NONE,
                true, rootMode ? Boolean.TRUE : null, validZone,
                diagSummary, d.toString(), s.activeTabs, s.cycles, s.requests, s.retry);
    }
}
