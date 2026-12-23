package in.medmate.pharmacy.feature.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import in.medmate.pharmacy.application.stock.StockService;
import in.medmate.pharmacy.application.stock.StockService.InventoryBody;
import in.medmate.pharmacy.application.stock.StockService.InventoryPage;
import in.medmate.pharmacy.application.stock.StockService.InventorySummary;
import in.medmate.pharmacy.application.stock.StockService.MedicineSearch;
import in.medmate.pharmacy.application.stock.StockService.PurchaseBody;
import in.medmate.pharmacy.application.stock.StockService.PurchasePage;
import in.medmate.pharmacy.application.stock.StockService.RackPage;
import in.medmate.pharmacy.application.stock.StockService.StatsView;
import in.medmate.pharmacy.application.stock.StockService.Validation;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class StockControllerTest {

  private final StockService stock = mock(StockService.class);
  private final StockController controller = new StockController(stock);

  @Test
  void routesDelegateToTheShelf() throws Exception {
    PurchasePage page =
        new PurchasePage(List.of(), new StatsView("0.00", 0, 0, "0.00", 0), 1, 25, 0);
    PurchaseBody purchase = new PurchaseBody(null);
    InventoryPage inventory =
        new InventoryPage(
            List.of(), new InventorySummary(0, 0, "0.00", "0.00", 0, 0, 0, "0.00"), 1, 25, 0);
    InventoryBody product = new InventoryBody(null);
    RackPage racks = new RackPage(List.of("A1"), List.of(), 1, 25, 1);
    MedicineSearch search = new MedicineSearch(List.of());
    Validation validation = new Validation(List.of(), List.of(), List.of());
    var body = new ObjectMapper().readTree("{\"invoiceNo\":\"INV-1\"}");
    when(stock.listPurchases("1", "25", "inv", "2026-11-01", "2026-11-14", "DR", "DST-001"))
        .thenReturn(page);
    when(stock.getPurchase("PUR-001")).thenReturn(purchase);
    when(stock.createPurchase(body)).thenReturn(purchase);
    when(stock.returnPurchase("PUR-001", "key", body)).thenReturn(purchase);
    when(stock.listInventory("1", "25", "para", "low")).thenReturn(inventory);
    when(stock.getInventory("DR")).thenReturn(product);
    when(stock.reorder("DR", body)).thenReturn(product);
    when(stock.sellLoose("DR", body)).thenReturn(product);
    when(stock.onlineSellable("DR", body)).thenReturn(product);
    when(stock.hsn("DR", body)).thenReturn(product);
    when(stock.onlinePrice("DR", body)).thenReturn(product);
    when(stock.clearOnlinePrice("DR")).thenReturn(product);
    when(stock.listRacks("1", "25")).thenReturn(racks);
    when(stock.createRack(body)).thenReturn(racks);
    when(stock.location("DR", body)).thenReturn(product);
    when(stock.bulkLocation(body)).thenReturn(racks);
    when(stock.search("para", "20")).thenReturn(search);
    when(stock.validate(body)).thenReturn(validation);

    assertThat(
            controller
                .listPurchases("1", "25", "inv", "2026-11-01", "2026-11-14", "DR", "DST-001")
                .getStatusCode())
        .isEqualTo(HttpStatus.OK);
    assertThat(
            controller
                .listPurchases("1", "25", "inv", "2026-11-01", "2026-11-14", "DR", "DST-001")
                .getBody()
                .data())
        .isEqualTo(page);
    assertThat(controller.getPurchase("PUR-001").getBody().success()).isTrue();
    assertThat(controller.createPurchase(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.returnPurchase("PUR-001", "key", body).getStatusCode())
        .isEqualTo(HttpStatus.CREATED);
    assertThat(controller.listInventory("1", "25", "para", "low").getBody().data().summary().cost())
        .isEqualTo("0.00");
    assertThat(controller.getInventory("DR").getBody().data()).isEqualTo(product);
    assertThat(controller.reorder("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.sellLoose("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.onlineSellable("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.hsn("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.onlinePrice("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.clearOnlinePrice("DR").getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.listRacks("1", "25").getBody().data().racks()).containsExactly("A1");
    assertThat(controller.createRack(body).getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(controller.location("DR", body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.bulkLocation(body).getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(controller.search("para", "20").getBody().data().medicines()).isEmpty();
    assertThat(controller.validate(body).getBody().data().missing()).isEmpty();
  }
}
