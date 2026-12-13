package in.medmate.pharmacy.infrastructure.logging;

import in.medmate.pharmacy.shared.exception.ApiException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;

@Aspect
@Component
public class ApplicationLoggingAspect {

  private static final Logger log = LoggerFactory.getLogger(ApplicationLoggingAspect.class);

  @Around(
      "execution(public * in.medmate.pharmacy.application..*(..))"
          + " && !@annotation(org.springframework.scheduling.annotation.Scheduled)")
  public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
    String previousClass = MDC.get("class_name");
    String previousMethod = MDC.get("method_name");
    String className = joinPoint.getSignature().getDeclaringType().getSimpleName();
    String methodName = joinPoint.getSignature().getName();
    MDC.put("class_name", className);
    MDC.put("method_name", methodName);
    long started = System.nanoTime();
    try {
      Object result = joinPoint.proceed();
      log.debug("exit {}.{} durationMs={}", className, methodName, elapsed(started));
      return result;
    } catch (ApiException exception) {
      if (exception.getStatus().is5xxServerError()) {
        log.error("fail {}.{}", className, methodName, exception);
      } else {
        log.warn(
            "fail {}.{} status={} message={}",
            className,
            methodName,
            exception.getStatus().value(),
            exception.getMessage());
      }
      throw exception;
    } catch (Exception exception) {
      log.error("fail {}.{}", className, methodName, exception);
      throw exception;
    } finally {
      restore("class_name", previousClass);
      restore("method_name", previousMethod);
    }
  }

  private static long elapsed(long started) {
    return (System.nanoTime() - started) / 1_000_000L;
  }

  private static void restore(String key, String previous) {
    if (previous == null) {
      MDC.remove(key);
    } else {
      MDC.put(key, previous);
    }
  }
}
