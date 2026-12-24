package in.medmate.pharmacy.launch;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.Advised;
import org.springframework.aop.support.AopUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.config.ScheduledTaskHolder;

/**
 * Every job of the server. A job that loses its schedule never runs, and nobody notices. A job that
 * loses its lock runs once on each server. A new job belongs in this table.
 */
class LaunchJobsIT extends LaunchIT {

  private static final Map<String, String> LOCKS =
      new TreeMap<>(
          Map.ofEntries(
              Map.entry("ApprovalSweep.sweep", "approvalSweep"),
              Map.entry("AuditCheck.unfinished", "auditCheck"),
              Map.entry("ChannelWatch.check", "channelWatch"),
              Map.entry("IdentityPurge.purge", "identityPurge"),
              Map.entry("OfferSweep.sweep", "orderOfferSweep"),
              Map.entry("OrderExpiry.sweep", "orderExpiry"),
              Map.entry("OutboxSender.purge", "sendLogPurge"),
              Map.entry("OutboxSender.send", "outboxSender"),
              // Each server keeps its own open pages alive, so this one must run on all of them.
              Map.entry("PharmacyInboxHeartbeat.ping", "none"),
              Map.entry("RiderIdleSweep.sweep", "riderIdleSweep"),
              Map.entry("StockDigestSweep.sweep", "pharmacyStockDigest")));

  @Autowired private ApplicationContext context;
  @Autowired private ScheduledTaskHolder tasks;

  @Test
  void everyJobHasItsScheduleAndItsLock() {
    Map<String, String> found = new TreeMap<>();
    for (String name : context.getBeanDefinitionNames()) {
      Class<?> type = context.getType(name);
      if (type == null || !type.getName().startsWith("in.medmate.")) {
        continue;
      }
      Object bean = context.getBean(name);
      Class<?> target = AopUtils.getTargetClass(bean);
      for (Method method : target.getDeclaredMethods()) {
        if (!AnnotatedElementUtils.hasAnnotation(method, Scheduled.class)) {
          continue;
        }
        SchedulerLock lock = method.getAnnotation(SchedulerLock.class);
        found.put(
            target.getSimpleName() + "." + method.getName(), lock == null ? "none" : lock.name());
        if (lock != null) {
          assertThat(Arrays.stream(((Advised) bean).getAdvisors()))
              .as(target.getSimpleName())
              .anyMatch(advisor -> advisor.getClass().getName().contains("ScheduledLock"));
        }
      }
    }
    assertThat(found).isEqualTo(LOCKS);
    assertThat(found.values().stream().filter(name -> !"none".equals(name)))
        .doesNotHaveDuplicates();
  }

  @Test
  void springHasPlannedEveryJob() {
    TreeSet<String> planned = new TreeSet<>();
    tasks
        .getScheduledTasks()
        .forEach(
            task -> {
              String[] parts = task.getTask().getRunnable().toString().split("\\.");
              planned.add(
                  parts[parts.length - 2].replaceAll("\\$\\$.*", "")
                      + "."
                      + parts[parts.length - 1]);
            });
    assertThat(planned).isEqualTo(LOCKS.keySet());
  }
}
