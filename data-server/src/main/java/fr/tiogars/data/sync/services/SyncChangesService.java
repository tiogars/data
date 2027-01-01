package fr.tiogars.data.sync.services;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import fr.tiogars.data.products.GtinSyncQueries;
import fr.tiogars.data.products.GtinSyncQueries.GtinSyncItem;
import fr.tiogars.data.softwares.SoftwareSyncQueries;
import fr.tiogars.data.softwares.SoftwareSyncQueries.AndroidSyncItem;
import fr.tiogars.data.softwares.SoftwareSyncQueries.WingetSyncItem;
import fr.tiogars.data.sync.models.SyncChangesResponse;
import fr.tiogars.data.vehicles.VehicleSyncQueries;
import fr.tiogars.data.vehicles.VehicleSyncQueries.CarMileageSyncItem;
import fr.tiogars.data.vehicles.VehicleSyncQueries.CarSyncItem;

@Service
public class SyncChangesService {

    private static final int DEFAULT_SIZE = 100;
    private static final int MAX_SIZE = 500;
    private final GtinSyncQueries gtinSyncQueries;
    private final SoftwareSyncQueries softwareSyncQueries;
    private final VehicleSyncQueries vehicleSyncQueries;
    private final SyncCursorCodec cursorCodec;
    private final SyncDeletionEventService syncDeletionEventService;

    public SyncChangesService(
        GtinSyncQueries gtinSyncQueries,
        SoftwareSyncQueries softwareSyncQueries,
        VehicleSyncQueries vehicleSyncQueries,
        SyncCursorCodec cursorCodec,
        SyncDeletionEventService syncDeletionEventService
    ) {
        this.gtinSyncQueries = gtinSyncQueries;
        this.softwareSyncQueries = softwareSyncQueries;
        this.vehicleSyncQueries = vehicleSyncQueries;
        this.cursorCodec = cursorCodec;
        this.syncDeletionEventService = syncDeletionEventService;
    }

    public SyncChangesResponse<GtinSyncItem> getGtinChanges(String cursor, String updatedAfter, Integer requestedSize) {
        return buildResponse("gtin", gtinSyncQueries::findChanges, GtinSyncItem::updatedAt,
            GtinSyncItem::id, cursor, updatedAfter, requestedSize);
    }

    public SyncChangesResponse<CarSyncItem> getCarChanges(String cursor, String updatedAfter, Integer requestedSize) {
        return buildResponse("car", vehicleSyncQueries::findCarChanges, CarSyncItem::updatedAt,
            CarSyncItem::id, cursor, updatedAfter, requestedSize);
    }

    public SyncChangesResponse<AndroidSyncItem> getAndroidChanges(String cursor, String updatedAfter, Integer requestedSize) {
        return buildResponse("android", softwareSyncQueries::findAndroidChanges, AndroidSyncItem::updatedAt,
            AndroidSyncItem::id, cursor, updatedAfter, requestedSize);
    }

    public SyncChangesResponse<WingetSyncItem> getWingetChanges(String cursor, String updatedAfter, Integer requestedSize) {
        return buildResponse("winget", softwareSyncQueries::findWingetChanges, WingetSyncItem::updatedAt,
            WingetSyncItem::id, cursor, updatedAfter, requestedSize);
    }

    public SyncChangesResponse<CarMileageSyncItem> getCarMileageChanges(String cursor, String updatedAfter, Integer requestedSize) {
        return buildResponse("car-mileage", vehicleSyncQueries::findMileageChanges, CarMileageSyncItem::updatedAt,
            CarMileageSyncItem::id, cursor, updatedAfter, requestedSize);
    }

    private <T> SyncChangesResponse<T> buildResponse(
        String domain,
        SyncPageFetcher<T> fetcher,
        Function<T, Instant> itemUpdatedAt,
        Function<T, String> itemId,
        String cursor,
        String updatedAfter,
        Integer requestedSize
    ) {
        int size = normalizeSize(requestedSize);
        SyncCursorCodec.CursorState state = cursorCodec.decode(cursor);
        Instant effectiveUpdatedAfter = resolveUpdatedAfter(state, updatedAfter);
        Instant windowEnd = resolveWindowEnd(state);

        Instant lastUpdatedAt = state.lastUpdatedAt() == null ? effectiveUpdatedAfter : state.lastUpdatedAt();
        String lastId = state.lastId() == null ? "" : state.lastId();

        // On lit une ligne de plus que demande pour savoir s'il reste des changements.
        Pageable pageable = PageRequest.of(0, size + 1);
        List<T> fetched = fetcher.fetch(effectiveUpdatedAfter, windowEnd, lastUpdatedAt, lastId, pageable);

        boolean hasMore = fetched.size() > size;
        List<T> pageItems = fetched.stream()
            .limit(size)
            .toList();

        String nextCursor = null;
        if (hasMore && !pageItems.isEmpty()) {
            T last = pageItems.get(pageItems.size() - 1);
            nextCursor = cursorCodec.encode(itemUpdatedAt.apply(last), itemId.apply(last), effectiveUpdatedAfter.toString(), windowEnd);
        }

        List<String> deletedIds = syncDeletionEventService.findDeletedIds(domain, effectiveUpdatedAfter, windowEnd);

        return new SyncChangesResponse<>(
            pageItems,
            deletedIds,
            nextCursor,
            hasMore,
            pageItems.size()
        );
    }

    private Instant resolveUpdatedAfter(SyncCursorCodec.CursorState state, String requestUpdatedAfter) {
        if (state.updatedAfter() != null) {
            return parseInstant(state.updatedAfter(), "cursor.updatedAfter");
        }

        if (requestUpdatedAfter == null || requestUpdatedAfter.isBlank()) {
            return Instant.EPOCH;
        }

        return parseInstant(requestUpdatedAfter, "updatedAfter");
    }

    private Instant resolveWindowEnd(SyncCursorCodec.CursorState state) {
        if (state.windowEnd() != null) {
            return state.windowEnd();
        }

        return Instant.now();
    }

    private Instant parseInstant(String value, String fieldName) {
        try {
            return Instant.parse(value);
        } catch (Exception ex) {
            throw new IllegalArgumentException("Le parametre " + fieldName + " doit etre au format ISO-8601.", ex);
        }
    }

    private int normalizeSize(Integer requestedSize) {
        if (requestedSize == null) {
            return DEFAULT_SIZE;
        }

        if (requestedSize <= 0) {
            throw new IllegalArgumentException("Le parametre size doit etre superieur a 0.");
        }

        return Math.min(requestedSize, MAX_SIZE);
    }

    @FunctionalInterface
    private interface SyncPageFetcher<E> {
        List<E> fetch(Instant updatedAfter, Instant windowEnd, Instant lastUpdatedAt, String lastId, Pageable pageable);
    }
}
