package in.medmate.pharmacy.persistence.catalog;

import in.medmate.pharmacy.domain.catalog.CatalogProduct;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CatalogProductRepository extends JpaRepository<CatalogProduct, String> {}
