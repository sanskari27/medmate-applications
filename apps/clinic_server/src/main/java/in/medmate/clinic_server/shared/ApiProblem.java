package in.medmate.clinic_server.shared;

import java.util.List;
import org.springframework.http.HttpStatus;

public final class ApiProblem extends RuntimeException {

    private final HttpStatus status;
    private final String title;
    private final String code;
    private final List<Field> fields;

    public ApiProblem(HttpStatus status, String title, String code, String detail) {
        this(status, title, code, detail, List.of());
    }

    public ApiProblem(HttpStatus status, String title, String code, String detail, List<Field> fields) {
        super(detail);
        this.status = status;
        this.title = title;
        this.code = code;
        this.fields = List.copyOf(fields);
    }

    public HttpStatus status() {
        return status;
    }

    public String title() {
        return title;
    }

    public String code() {
        return code;
    }

    public List<Field> fields() {
        return fields;
    }

    public record Field(String name, String detail) {}
}
