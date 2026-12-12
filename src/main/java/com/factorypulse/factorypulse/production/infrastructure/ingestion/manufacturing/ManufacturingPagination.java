package com.factorypulse.factorypulse.production.infrastructure.ingestion.manufacturing;

final class ManufacturingPagination {

    private static final int MAX_PAGE_SIZE = 100;

    private ManufacturingPagination() {
    }

    static void validatePageSize(int pageSize) {
        if (pageSize < 1 || pageSize > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException(
                    "Page size must be between 1 and " + MAX_PAGE_SIZE
            );
        }
    }
}