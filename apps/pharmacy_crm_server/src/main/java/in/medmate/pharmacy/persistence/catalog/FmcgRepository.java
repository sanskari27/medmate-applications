package in.medmate.pharmacy.persistence.catalog;

import in.medmate.pharmacy.domain.catalog.Fmcg;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface FmcgRepository extends JpaRepository<Fmcg, String> {

  String WHERE =
      """
      where (:hasText = false
          or lower(f.productId) = :exact
          or lower(coalesce(f.productName, '')) like :contains escape '\\'
          or lower(coalesce(f.displayName, '')) like :contains escape '\\'
          or lower(coalesce(f.marketerName, '')) like :contains escape '\\'
          or lower(coalesce(f.marketingCompany, '')) like :contains escape '\\'
          or lower(coalesce(f.productForm, '')) like :prefix escape '\\'
          or lower(coalesce(f.type, '')) like :prefix escape '\\')
        and (:display = 'any'
          or (:display = 'missing' and f.displayName is null)
          or (:display = 'present' and f.displayName is not null))
        and (:formLike is null
          or lower(coalesce(f.productForm, '')) like :formLike escape '\\')
        and (:typeLike is null
          or lower(coalesce(f.type, '')) like :typeLike escape '\\')
        and (:marketerLike is null
          or lower(coalesce(f.marketerName, '')) like :marketerLike escape '\\'
          or lower(coalesce(f.marketingCompany, '')) like :marketerLike escape '\\')
      """;

  List<Fmcg> findByProductIdIn(Collection<String> ids);

  @Query(
      value = "select f from Fmcg f " + WHERE,
      countQuery = "select count(f) from Fmcg f " + WHERE)
  Page<Fmcg> list(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      Pageable pageable);

  @Query(
      value =
          "select distinct f from Fmcg f join f.categories category where lower(category) = lower(:category)",
      countQuery =
          "select count(distinct f) from Fmcg f join f.categories category where lower(category) = lower(:category)")
  Page<Fmcg> byCategory(@Param("category") String category, Pageable pageable);

  @Query(
      "select count(distinct f) from Fmcg f join f.categories category where lower(category) = lower(:category)")
  long countByCategory(@Param("category") String category);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.pictured = true
      """)
  long countPicturedByCategory(@Param("category") String category);

  @Query(
      value = "select f from Fmcg f " + WHERE + " and f.productId in :ids",
      countQuery = "select count(f) from Fmcg f " + WHERE + " and f.productId in :ids")
  Page<Fmcg> listAmong(
      @Param("hasText") boolean hasText,
      @Param("exact") String exact,
      @Param("contains") String contains,
      @Param("prefix") String prefix,
      @Param("display") String display,
      @Param("formLike") String formLike,
      @Param("typeLike") String typeLike,
      @Param("marketerLike") String marketerLike,
      @Param("ids") Collection<String> ids,
      Pageable pageable);

  @Query(
      value =
          """
          select distinct f from Fmcg f join f.categories category
          where lower(category) = lower(:category) and f.productId in :ids
          """,
      countQuery =
          """
          select count(distinct f) from Fmcg f join f.categories category
          where lower(category) = lower(:category) and f.productId in :ids
          """)
  Page<Fmcg> byCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids, Pageable pageable);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.productId in :ids
      """)
  long countByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);

  @Query(
      """
      select count(distinct f) from Fmcg f join f.categories category
      where lower(category) = lower(:category) and f.pictured = true and f.productId in :ids
      """)
  long countPicturedByCategoryAmong(
      @Param("category") String category, @Param("ids") Collection<String> ids);
}
