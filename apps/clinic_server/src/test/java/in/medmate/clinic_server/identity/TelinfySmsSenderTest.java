package in.medmate.clinic_server.identity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TelinfySmsSenderTest {

    @Test
    void sendsEachTemplateAndRejectsANonIndianNumber() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(TelinfySmsSender.BASE_URL + "/sms/send"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(TelinfySmsSender.BASE_URL + "/sms/send"))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));
        TelinfySmsSender sender =
                new TelinfySmsSender(builder.baseUrl(TelinfySmsSender.BASE_URL).build());

        sender.send("+919876543210", "111111", OtpPurpose.LOGIN);
        sender.send("+919876543210", "222222", OtpPurpose.SIGNUP);
        server.verify();

        assertThatThrownBy(() -> sender.send("9876543210", "111111", OtpPurpose.LOGIN))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
