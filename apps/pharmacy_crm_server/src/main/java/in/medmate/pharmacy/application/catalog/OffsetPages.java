package in.medmate.pharmacy.application.catalog;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

final class OffsetPages implements Pageable {

  private final int offset;
  private final int limit;
  private final Sort sort;

  OffsetPages(int offset, int limit, Sort sort) {
    this.offset = offset;
    this.limit = limit;
    this.sort = sort;
  }

  @Override
  public int getPageNumber() {
    return offset / Math.max(limit, 1);
  }

  @Override
  public int getPageSize() {
    return limit;
  }

  @Override
  public long getOffset() {
    return offset;
  }

  @Override
  public Sort getSort() {
    return sort;
  }

  @Override
  public Pageable next() {
    return new OffsetPages(offset + limit, limit, sort);
  }

  @Override
  public Pageable previousOrFirst() {
    return offset <= limit ? first() : new OffsetPages(Math.max(0, offset - limit), limit, sort);
  }

  @Override
  public Pageable first() {
    return new OffsetPages(0, limit, sort);
  }

  @Override
  public Pageable withPage(int pageNumber) {
    return new OffsetPages(pageNumber * limit, limit, sort);
  }

  @Override
  public boolean hasPrevious() {
    return offset > 0;
  }
}
