package in.bhairavi.app.investor.application;

import java.time.LocalDate;
import java.time.MonthDay;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import in.bhairavi.app.investor.InvestorEvents;
import in.bhairavi.app.investor.InvestorEvents.Occasion;
import in.bhairavi.app.investor.domain.Investor;
import in.bhairavi.app.investor.infra.InvestorRepository;
import in.bhairavi.app.notification.Alert;
import in.bhairavi.app.notification.NotificationEvent;
import in.bhairavi.app.shared.text.Texts;
import in.bhairavi.app.notification.NotificationFacade;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Investor birthday and wedding anniversary reminders (NTF-02) on the day, at the morning time, to the staff member
 * who added the investor (owner default, 9 Dec 2026). Never to the investor (NTF-04). A 29 February date is
 * remembered on 28 February in other years. One alert per person per kind per day; running again sends nothing new.
 */
@Service
public class InvestorReminders {

    private static final Logger log = LoggerFactory.getLogger(InvestorReminders.class);

    private final InvestorRepository repository;
    private final NotificationFacade alerts;
    private final ApplicationEventPublisher events;

    InvestorReminders(InvestorRepository repository, NotificationFacade alerts, ApplicationEventPublisher events) {
        this.repository = repository;
        this.alerts = alerts;
        this.events = events;
    }

    @Transactional
    public int morning(LocalDate today) {
        List<Integer> days = new ArrayList<>(List.of(today.getDayOfMonth()));
        boolean leapDayToday = today.getMonthValue() == 2 && today.getDayOfMonth() == 28 && !today.isLeapYear();
        if (leapDayToday) {
            days.add(29);
        }
        Map<Occasion, Map<UUID, List<Investor>>> byOccasion = new LinkedHashMap<>();
        int count = 0;
        for (Investor i : repository.findOccasions(today.getMonthValue(), days)) {
            for (Occasion o : Occasion.values()) {
                LocalDate d = o == Occasion.BIRTHDAY ? i.getDob() : i.getAnniversary();
                if (d == null || !falls(d, today, leapDayToday)) {
                    continue;
                }
                events.publishEvent(new InvestorEvents.OccasionToday(o + ":" + i.getId() + ":" + today, o, today,
                        i.getId(), i.getCreatedBy()));
                count++;
                if (i.getCreatedBy() != null) {
                    byOccasion.computeIfAbsent(o, k -> new LinkedHashMap<>())
                            .computeIfAbsent(i.getCreatedBy(), k -> new ArrayList<>()).add(i);
                }
            }
        }
        byOccasion.forEach((o, perUser) -> perUser.forEach((user, list) -> send(today, o, user, list)));
        if (count > 0) {
            log.info("Investor birthday/anniversary reminders for {}: {}", today, count);
        }
        return count;
    }

    private static boolean falls(LocalDate date, LocalDate today, boolean leapDayToday) {
        MonthDay md = MonthDay.from(date);
        return md.equals(MonthDay.from(today)) || (leapDayToday && md.equals(MonthDay.of(2, 29)));
    }

    private void send(LocalDate today, Occasion o, UUID user, List<Investor> list) {
        boolean one = list.size() == 1;
        String key = o == Occasion.BIRTHDAY ? "birthday" : "anniversary";
        String link = one ? "/investors/" + list.get(0).getId() : "/investors";
        List<Alert.Line> lines = list.stream()
                .map(i -> new Alert.Line(name(i), null, null, "/investors/" + i.getId())).toList();
        Alert alert = new Alert(Texts.count(key + ".title", list.size(), name(list.get(0))),
                Texts.count(key + ".message", list.size(), name(list.get(0))), lines, null, link);
        alerts.send(o == Occasion.BIRTHDAY ? NotificationEvent.BIRTHDAY : NotificationEvent.ANNIVERSARY, List.of(user),
                alert, one ? "INVESTOR" : null, one ? list.get(0).getId() : null, o + ":" + today);
    }

    private static String name(Investor i) {
        return Texts.get("line.customer", i.getNameEn(), i.getCustomerNo());
    }
}
