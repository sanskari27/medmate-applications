package in.medmate.pharmacy.infrastructure.logging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import in.medmate.pharmacy.shared.exception.ApiException;
import jakarta.servlet.FilterChain;
import java.io.IOException;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LoggingTest {

  @AfterEach
  void clear() {
    MDC.clear();
  }

  @Test
  void requestFilterKeepsASafeIdAndClearsTheContext() throws Exception {
    RequestLoggingFilter filter = new RequestLoggingFilter();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(RequestLoggingFilter.HEADER, "req-1");
    MockHttpServletResponse response = new MockHttpServletResponse();
    FilterChain chain =
        (servletRequest, servletResponse) -> {
          assertThat(MDC.get("request_id")).isEqualTo("req-1");
          MDC.put("account_id", "acc");
        };
    filter.doFilter(request, response, chain);
    assertThat(response.getHeader(RequestLoggingFilter.HEADER)).isEqualTo("req-1");
    assertThat(MDC.get("request_id")).isNull();
    assertThat(MDC.get("account_id")).isNull();
  }

  @Test
  void requestFilterReplacesAnUnsafeId() throws Exception {
    RequestLoggingFilter filter = new RequestLoggingFilter();
    MockHttpServletRequest request = new MockHttpServletRequest();
    request.addHeader(RequestLoggingFilter.HEADER, "bad id");
    MockHttpServletResponse response = new MockHttpServletResponse();
    filter.doFilter(request, response, (servletRequest, servletResponse) -> {});
    assertThat(response.getHeader(RequestLoggingFilter.HEADER)).hasSize(36);
  }

  @Test
  void aspectLogsSuccessAndFailureAndRestoresContext() throws Throwable {
    ApplicationLoggingAspect aspect = new ApplicationLoggingAspect();
    ProceedingJoinPoint joinPoint = joinPoint("current");
    when(joinPoint.proceed()).thenReturn("ok");
    MDC.put("class_name", "outer");
    MDC.put("method_name", "outerMethod");
    assertThat(aspect.around(joinPoint)).isEqualTo("ok");
    assertThat(MDC.get("class_name")).isEqualTo("outer");
    assertThat(MDC.get("method_name")).isEqualTo("outerMethod");

    MDC.clear();
    when(joinPoint.proceed()).thenReturn("again");
    assertThat(aspect.around(joinPoint)).isEqualTo("again");
    assertThat(MDC.get("class_name")).isNull();

    doThrow(ApiException.badRequest("Check the name.")).when(joinPoint).proceed();
    assertThatThrownBy(() -> aspect.around(joinPoint)).isInstanceOf(ApiException.class);
    assertThat(MDC.get("method_name")).isNull();

    doThrow(ApiException.internalError("down")).when(joinPoint).proceed();
    assertThatThrownBy(() -> aspect.around(joinPoint)).isInstanceOf(ApiException.class);

    doThrow(new IOException("disk")).when(joinPoint).proceed();
    assertThatThrownBy(() -> aspect.around(joinPoint)).isInstanceOf(IOException.class);
    assertThat(MDC.get("class_name")).isNull();
  }

  private static ProceedingJoinPoint joinPoint(String method) {
    ProceedingJoinPoint joinPoint = mock(ProceedingJoinPoint.class);
    Signature signature = mock(Signature.class);
    when(signature.getDeclaringType()).thenReturn((Class) LoggingTest.class);
    when(signature.getName()).thenReturn(method);
    when(joinPoint.getSignature()).thenReturn(signature);
    return joinPoint;
  }
}
