package in.medmate.pharmacy_server.support.web;

import in.medmate.pharmacy_server.identity.web.Current;
import in.medmate.pharmacy_server.shared.error.ApiProblem;
import in.medmate.pharmacy_server.shared.web.PageQuery;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class SupportController {

    private final SupportService support;

    public SupportController(SupportService support) {
        this.support = support;
    }

    @GetMapping("/support/faqs")
    public List<SupportViews.FaqView> faqs(Authentication authentication) {
        return support.faqs(Current.require(authentication));
    }

    @PostMapping("/support/faqs")
    public SupportViews.FaqView createFaq(Authentication authentication, @RequestBody FaqRequest request) {
        return support.createFaq(Current.require(authentication), request.question(), request.answer());
    }

    @PatchMapping("/support/faqs/{id}")
    public SupportViews.FaqView updateFaq(
            Authentication authentication, @PathVariable UUID id, @RequestBody FaqUpdate request) {
        if (request.published() == null) {
            throw new ApiProblem(HttpStatus.BAD_REQUEST, "Bad request", "Published is required.");
        }
        return support.updateFaq(
                Current.require(authentication), id, request.question(), request.answer(), request.published());
    }

    @PostMapping("/support/faqs/order")
    public List<SupportViews.FaqView> reorder(Authentication authentication, @RequestBody FaqOrder request) {
        return support.reorder(Current.require(authentication), request.ids());
    }

    @PostMapping("/support/cases")
    public SupportViews.CaseDetail createCase(Authentication authentication, @RequestBody CaseRequest request) {
        return support.createCase(
                Current.require(authentication),
                request.kind(),
                request.subject(),
                request.category(),
                request.details());
    }

    @GetMapping("/support/cases")
    public SupportViews.CaseList cases(
            Authentication authentication,
            @RequestParam(required = false) String page,
            @RequestParam(required = false) String size) {
        return support.cases(Current.require(authentication), PageQuery.parse(page, size));
    }

    @GetMapping("/support/cases/{id}")
    public SupportViews.CaseDetail caseDetail(Authentication authentication, @PathVariable UUID id) {
        return support.caseDetail(Current.require(authentication), id);
    }

    @PostMapping(path = "/support/cases/{id}/messages", consumes = MediaType.APPLICATION_JSON_VALUE)
    public SupportViews.MessageView message(
            Authentication authentication, @PathVariable UUID id, @RequestBody MessageRequest request) {
        return support.message(Current.require(authentication), id, request.text(), null, null);
    }

    @PostMapping(path = "/support/cases/{id}/messages", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SupportViews.MessageView messagePhoto(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestParam(value = "text", required = false) String text,
            @RequestPart(value = "image", required = false) MultipartFile image)
            throws IOException {
        byte[] bytes = image == null || image.isEmpty() ? null : image.getBytes();
        String type = image == null ? null : image.getContentType();
        return support.message(Current.require(authentication), id, text, bytes, type);
    }

    @PostMapping("/support/cases/{id}/claim")
    public SupportViews.CaseDetail claim(Authentication authentication, @PathVariable UUID id) {
        return support.claim(Current.require(authentication), id);
    }

    @PostMapping("/support/cases/{id}/resolve")
    public SupportViews.CaseDetail resolve(Authentication authentication, @PathVariable UUID id) {
        return support.resolve(Current.require(authentication), id);
    }

    public record FaqRequest(String question, String answer) {}

    public record FaqUpdate(String question, String answer, Boolean published) {}

    public record FaqOrder(List<UUID> ids) {}

    public record CaseRequest(String kind, String subject, String category, String details) {}

    public record MessageRequest(String text) {}
}
