package in.medmate.pharmacy.application.prep;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.audit.StaffAudit;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.DrugPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.FmcgPublic;
import in.medmate.pharmacy.application.catalog.CatalogDocuments.PublicProducts;
import in.medmate.pharmacy.application.catalog.CatalogProductService;
import in.medmate.pharmacy.domain.audit.AuditEntry;
import in.medmate.pharmacy.domain.audit.AuditFields;
import in.medmate.pharmacy.domain.identity.StaffRight;
import in.medmate.pharmacy.domain.prep.PrepLine;
import in.medmate.pharmacy.domain.prep.PrepList;
import in.medmate.pharmacy.domain.prep.PrepRules;
import in.medmate.pharmacy.domain.prep.PrepRules.CsvRow;
import in.medmate.pharmacy.domain.prep.PrepRules.Line;
import in.medmate.pharmacy.persistence.prep.PrepLineRepository;
import in.medmate.pharmacy.persistence.prep.PrepListRepository;
import in.medmate.pharmacy.persistence.stock.InventoryBatchRepository;
import in.medmate.pharmacy.shared.clock.AppClock;
import in.medmate.pharmacy.shared.exception.ApiException;
import in.medmate.pharmacy.shared.security.CurrentPrincipal;
import in.medmate.pharmacy.shared.security.Principal;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PrepService {

  private static final Logger log = LoggerFactory.getLogger(PrepService.class);
  private static final ObjectMapper JSON = new ObjectMapper();
  private static final TypeReference<Map<String, Object>> MAP = new TypeReference<>() {};

  private final PrepListRepository lists;
  private final PrepLineRepository lines;
  private final CatalogProductService catalogProducts;
  private final InventoryBatchRepository batches;
  private final AppClock clock;
  private final StaffAudit audit;

  public PrepService(
      PrepListRepository lists,
      PrepLineRepository lines,
      CatalogProductService catalogProducts,
      InventoryBatchRepository batches,
      AppClock clock,
      StaffAudit audit) {
    this.lists = lists;
    this.lines = lines;
    this.catalogProducts = catalogProducts;
    this.batches = batches;
    this.clock = clock;
    this.audit = audit;
  }

  @Transactional(readOnly = true)
  public SheetList list() {
    Principal actor = open();
    List<PrepList> rows = lists.findByOwnerAccountIdOrderByUpdatedAtDescIdDesc(actor.accountId());
    Map<UUID, Integer> totals = counts(rows);
    List<Summary> views = new ArrayList<>();
    for (PrepList row : rows) {
      views.add(summary(row, totals.getOrDefault(row.getId(), 0)));
    }
    return new SheetList(views);
  }

  @Transactional
  public Created create(JsonNode body) {
    Principal actor = open();
    String name = check(() -> PrepRules.name(fields(body)));
    if (lists.existsByOwnerAccountIdAndNameKey(actor.accountId(), PrepRules.nameKey(name))) {
      throw ApiException.conflict(PrepRules.NAME_TAKEN);
    }
    PrepList row = store(PrepList.create(actor.accountId(), name, clock.instant()));
    audit.write(
        AuditEntry.of("prep.create", AuditFields.PREP_SHEET, row.getId())
            .change("listName", null, name));
    return new Created(summary(row, 0));
  }

  @Transactional(readOnly = true)
  public Sheet get(UUID id) {
    Principal actor = open();
    PrepList sheet = sheet(actor.accountId(), id);
    return detail(sheet, lines.findByListIdOrderByPositionAsc(sheet.getId()));
  }

  @Transactional
  public Created rename(UUID id, JsonNode body) {
    Principal actor = open();
    PrepList sheet = locked(actor.accountId(), id);
    String name = check(() -> PrepRules.name(fields(body)));
    if (lists.existsByOwnerAccountIdAndNameKeyAndIdNot(
        actor.accountId(), PrepRules.nameKey(name), sheet.getId())) {
      throw ApiException.conflict(PrepRules.NAME_TAKEN);
    }
    audit.write(
        AuditEntry.of("prep.change", AuditFields.PREP_SHEET, id)
            .change("listName", sheet.getName(), name));
    sheet.rename(name, clock.instant());
    int count = (int) lines.countByListId(sheet.getId());
    return new Created(summary(store(sheet), count));
  }

  @Transactional
  public Sheet replace(UUID id, JsonNode body) {
    Principal actor = open();
    PrepList sheet = locked(actor.accountId(), id);
    List<Line> parsed = check(() -> PrepRules.lines(rawLines(body)));
    List<Map<String, Object>> removed = fields(stored(sheet.getId()));
    List<Map<String, Object>> added = fields(parsed);
    for (Map<String, Object> line : fields(parsed)) {
      if (removed.remove(line)) {
        added.remove(line);
      }
    }
    audit.write(
        AuditEntry.of("prep.change", AuditFields.PREP_SHEET, id).change("lines", removed, added));
    lines.deleteForList(sheet.getId());
    if (!parsed.isEmpty()) {
      List<PrepLine> rows = new ArrayList<>();
      int position = 1;
      for (Line line : parsed) {
        rows.add(PrepLine.create(sheet.getId(), position, line));
        position++;
      }
      lines.saveAll(rows);
    }
    sheet.touch(clock.instant());
    lists.saveAndFlush(sheet);
    return detail(sheet, lines.findByListIdOrderByPositionAsc(sheet.getId()));
  }

  @Transactional
  public void delete(UUID id) {
    Principal actor = open();
    PrepList sheet = locked(actor.accountId(), id);
    audit.write(
        AuditEntry.of("prep.delete", AuditFields.PREP_SHEET, id)
            .change("listName", sheet.getName(), null));
    lists.delete(sheet);
  }

  private List<Line> stored(UUID listId) {
    return lines.findByListIdOrderByPositionAsc(listId).stream().map(PrepService::toLine).toList();
  }

  private static List<Map<String, Object>> fields(List<Line> lines) {
    List<Map<String, Object>> rows = new ArrayList<>();
    for (Line line : lines) {
      Map<String, Object> row = new LinkedHashMap<>();
      row.put("productId", line.productId());
      row.put("batchNo", line.batchNo());
      row.put("expiry", line.expiry());
      row.put("qty", line.qty());
      row.put("free", line.free());
      row.put("rate", money(line.rate()));
      row.put("mrp", money(line.mrp()));
      row.put("gst", line.gst());
      rows.add(row);
    }
    return rows;
  }

  public ExportFile export(UUID id) {
    Principal actor = open();
    PrepList sheet = sheet(actor.accountId(), id);
    List<Line> parsed = stored(sheet.getId());
    check(
        () -> {
          PrepRules.ready(parsed);
          return null;
        });
    List<CsvRow> filed = new ArrayList<>();
    Map<String, Copy> resolved = new HashMap<>();
    int number = 1;
    for (Line line : parsed) {
      Copy copy = resolved.get(line.productId());
      if (copy == null) {
        copy = lookup(actor.accountId(), sheet.getId(), line.productId());
        resolved.put(line.productId(), copy);
      }
      if (copy.problem() != null) {
        throw ApiException.conflict(PrepRules.row(number, copy.problem()));
      }
      filed.add(
          new CsvRow(
              line.productId(),
              copy.name(),
              line.batchNo(),
              line.expiry(),
              line.qty(),
              line.free(),
              line.rate(),
              copy.mrp(),
              batchGst(line.productId(), line.batchNo())));
      number++;
    }
    return new ExportFile(PrepRules.fileName(sheet.getName()), PrepRules.csv(filed));
  }

  public record Summary(UUID id, String name, int lineCount, Instant updatedAt) {}

  public record Created(Summary list) {}

  public record SheetList(List<Summary> lists) {}

  public record LineView(
      int position,
      String productId,
      String productName,
      String batchNo,
      String expiry,
      Integer qty,
      Integer free,
      String rate,
      String mrp,
      Integer gst) {}

  public record Detail(UUID id, String name, Instant updatedAt, List<LineView> lines) {}

  public record Sheet(Detail list) {}

  public record ExportFile(String fileName, String body) {}

  private Integer batchGst(String productId, String batchNo) {
    List<Integer> rates = batches.gstFor(productId, batchNo);
    if (rates.isEmpty()) {
      return null;
    }
    return rates.get(0);
  }

  private Copy lookup(UUID accountId, UUID listId, String productId) {
    PublicProducts found = catalog(accountId, listId, () -> catalogProducts.many(productId));
    DrugPublic drug = findDrug(found, productId);
    FmcgPublic fmcg = findFmcg(found, productId);
    if (drug != null && fmcg != null) {
      return Copy.ambiguous();
    }
    if (drug != null) {
      return Copy.ok(
          PrepRules.catalogName(drug.productName(), drug.displayName(), productId), drug.mrp());
    }
    if (fmcg != null) {
      return Copy.ok(
          PrepRules.catalogName(fmcg.productName(), fmcg.displayName(), productId), fmcg.mrp());
    }
    return Copy.missing();
  }

  private PublicProducts catalog(UUID accountId, UUID listId, Supplier<PublicProducts> call) {
    try {
      return call.get();
    } catch (ApiException ex) {
      if (ex.getStatus() != HttpStatus.SERVICE_UNAVAILABLE) {
        throw ex;
      }
      // The catalog failure can carry a SQL message. Log the ids only.
      log.error("catalog unavailable accountId={} listId={}", accountId, listId);
      throw ApiException.unavailable(PrepRules.CATALOG_DOWN);
    }
  }

  private static DrugPublic findDrug(PublicProducts found, String productId) {
    if (found.drug() == null) {
      return null;
    }
    for (DrugPublic row : found.drug()) {
      if (productId.equals(row.productId())) {
        return row;
      }
    }
    return null;
  }

  private static FmcgPublic findFmcg(PublicProducts found, String productId) {
    if (found.fmcg() == null) {
      return null;
    }
    for (FmcgPublic row : found.fmcg()) {
      if (productId.equals(row.productId())) {
        return row;
      }
    }
    return null;
  }

  private Map<UUID, Integer> counts(List<PrepList> rows) {
    Map<UUID, Integer> totals = new HashMap<>();
    if (rows.isEmpty()) {
      return totals;
    }
    List<UUID> ids = new ArrayList<>();
    for (PrepList row : rows) {
      ids.add(row.getId());
    }
    for (Object[] row : lines.counts(ids)) {
      totals.put((UUID) row[0], ((Number) row[1]).intValue());
    }
    return totals;
  }

  private PrepList locked(UUID ownerId, UUID id) {
    return lists.lock(ownerId, id).orElseThrow(() -> ApiException.notFound(PrepRules.MISSING));
  }

  private PrepList sheet(UUID ownerId, UUID id) {
    return lists
        .findByIdAndOwnerAccountId(id, ownerId)
        .orElseThrow(() -> ApiException.notFound(PrepRules.MISSING));
  }

  private PrepList store(PrepList row) {
    try {
      return lists.saveAndFlush(row);
    } catch (DataIntegrityViolationException ignored) {
      // The database message can include SQL bind values.
      throw ApiException.conflict(PrepRules.NAME_TAKEN);
    }
  }

  private Principal open() {
    Principal actor = CurrentPrincipal.require();
    if (!StaffRight.CATALOG_ACT.allows(actor)) {
      throw ApiException.forbidden(PrepRules.DENIED);
    }
    return actor;
  }

  private static Sheet detail(PrepList sheet, List<PrepLine> rows) {
    List<LineView> views = new ArrayList<>();
    for (PrepLine row : rows) {
      views.add(view(row));
    }
    return new Sheet(new Detail(sheet.getId(), sheet.getName(), sheet.getUpdatedAt(), views));
  }

  private static Summary summary(PrepList row, int lineCount) {
    return new Summary(row.getId(), row.getName(), lineCount, row.getUpdatedAt());
  }

  private static LineView view(PrepLine row) {
    String batch = row.getBatchNo();
    return new LineView(
        row.getPosition(),
        row.getProductId(),
        row.getProductName(),
        batch.isEmpty() ? null : batch,
        row.getExpiry(),
        row.getQty(),
        row.getFreeQty(),
        money(row.getRate()),
        money(row.getMrp()),
        row.getGst());
  }

  private static Line toLine(PrepLine row) {
    return new Line(
        row.getProductId(),
        row.getProductName(),
        row.getBatchNo(),
        row.getExpiry(),
        row.getQty(),
        row.getFreeQty(),
        row.getRate(),
        row.getMrp(),
        row.getGst());
  }

  private static String money(BigDecimal amount) {
    if (amount == null) {
      return null;
    }
    return PrepRules.money(amount);
  }

  private static Map<String, Object> fields(JsonNode body) {
    if (body == null || !body.isObject()) {
      return null;
    }
    return JSON.convertValue(body, MAP);
  }

  private static Object rawLines(JsonNode body) {
    Map<String, Object> fields = fields(body);
    if (fields == null) {
      return null;
    }
    return fields.get("lines");
  }

  private static <T> T check(Supplier<T> call) {
    try {
      return call.get();
    } catch (PrepRules.Invalid invalid) {
      throw ApiException.badRequest(invalid.getMessage());
    }
  }

  private record Copy(String name, String mrp, String problem) {
    static Copy ok(String name, String mrp) {
      return new Copy(name, mrp, null);
    }

    static Copy missing() {
      return new Copy(null, null, PrepRules.PRODUCT_MISSING);
    }

    static Copy ambiguous() {
      return new Copy(null, null, PrepRules.AMBIGUOUS);
    }
  }
}
