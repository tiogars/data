package fr.tiogars.data.sync.services;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import fr.tiogars.data.common.exceptions.DataNotFoundException;
import fr.tiogars.data.products.GtinSyncQueries.GtinSyncItem;
import fr.tiogars.data.products.gtin.entities.GtinEntity;
import fr.tiogars.data.products.gtin.repositories.GtinRepository;
import fr.tiogars.data.products.gtin.services.GtinDeleteAllService;
import fr.tiogars.data.products.gtin.services.GtinDeleteOneService;
import fr.tiogars.data.softwares.android.entities.AndroidEntity;
import fr.tiogars.data.softwares.android.repositories.AndroidRepository;
import fr.tiogars.data.softwares.android.services.AndroidDeleteAllService;
import fr.tiogars.data.softwares.android.services.AndroidDeleteOneService;
import fr.tiogars.data.softwares.winget.entities.WingetEntity;
import fr.tiogars.data.softwares.winget.repositories.WingetRepository;
import fr.tiogars.data.softwares.winget.services.WingetDeleteOneService;
import fr.tiogars.data.vehicles.car.entities.CarEntity;
import fr.tiogars.data.vehicles.car.repositories.CarRepository;
import fr.tiogars.data.vehicles.car.services.CarDeleteAllService;
import fr.tiogars.data.vehicles.car.services.CarDeleteOneService;
import fr.tiogars.data.vehicles.carmileage.entities.CarMileageEntity;
import fr.tiogars.data.vehicles.carmileage.repositories.CarMileageRepository;
import fr.tiogars.data.vehicles.carmileage.services.CarMileageDeleteOneService;

@SpringBootTest
class SyncChangesServiceIntegrationTest {

    @Autowired
    private SyncChangesService syncChangesService;

    @Autowired
    private GtinRepository gtinRepository;

    @Autowired
    private GtinDeleteOneService gtinDeleteOneService;

    @Autowired
    private GtinDeleteAllService gtinDeleteAllService;

    @Autowired
    private AndroidRepository androidRepository;

    @Autowired
    private AndroidDeleteOneService androidDeleteOneService;

    @Autowired
    private AndroidDeleteAllService androidDeleteAllService;

    @Autowired
    private WingetRepository wingetRepository;

    @Autowired
    private WingetDeleteOneService wingetDeleteOneService;

    @Autowired
    private CarRepository carRepository;

    @Autowired
    private CarMileageRepository carMileageRepository;

    @Autowired
    private CarDeleteOneService carDeleteOneService;

    @Autowired
    private CarDeleteAllService carDeleteAllService;

    @Autowired
    private CarMileageDeleteOneService carMileageDeleteOneService;

    @BeforeEach
    void cleanData() {
        gtinRepository.deleteAllInBatch();
        androidRepository.deleteAllInBatch();
        wingetRepository.deleteAllInBatch();
        carMileageRepository.deleteAllInBatch();
        carRepository.deleteAllInBatch();
    }

    @Test
    void shouldPaginateGtinChangesWithKeysetCursor() {
        List<String> savedIds = List.of(persistGtin(), persistGtin(), persistGtin())
            .stream()
            .sorted()
            .toList();

        var firstPage = syncChangesService.getGtinChanges(null, null, 2);

        assertThat(firstPage.getItems()).hasSize(2);
        assertThat(firstPage.isHasMore()).isTrue();
        assertThat(firstPage.getNextCursor()).isNotBlank();

        var secondPage = syncChangesService.getGtinChanges(firstPage.getNextCursor(), null, 2);

        assertThat(secondPage.getItems()).hasSize(1);
        assertThat(secondPage.isHasMore()).isFalse();
        assertThat(secondPage.getNextCursor()).isNull();

        List<String> returnedIds = Stream
            .concat(firstPage.getItems().stream(), secondPage.getItems().stream())
            .map(GtinSyncItem::id)
            .sorted()
            .toList();

        assertThat(returnedIds).isEqualTo(savedIds);
        assertThat(firstPage.getItems()).allSatisfy(item -> {
            assertThat(item.code()).isNotBlank();
            assertThat(item.description()).isEqualTo("Produit de test");
            assertThat(item.updatedAt()).isNotNull();
        });
    }

    @Test
    void shouldReturnEmptyPageWhenUpdatedAfterIsInTheFuture() {
        persistGtin();

        var response = syncChangesService.getGtinChanges(
            null,
            Instant.now().plusSeconds(3600).toString(),
            10
        );

        assertThat(response.getItems()).isEmpty();
        assertThat(response.isHasMore()).isFalse();
    }

    @Test
    void shouldKeepGtinSyncResponseFieldsWhenReadingChanges(@Autowired WebApplicationContext context) throws Exception {
        String id = persistGtin();

        MockMvcBuilders.webAppContextSetup(context).build()
            .perform(get("/api/v1/sync/gtin/changes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(id))
            .andExpect(jsonPath("$.items[0].code").isString())
            .andExpect(jsonPath("$.items[0].description").value("Produit de test"))
            .andExpect(jsonPath("$.items[0].updatedAt").isString())
            .andExpect(jsonPath("$.deletedIds").isArray())
            .andExpect(jsonPath("$.count").value(1));
    }

    @Test
    void shouldExposeSingleAndBulkDeletionsImmediatelyWhenSyncingGtins() {
        String one = persistGtin();
        String batchFirst = persistGtin();
        String batchSecond = persistGtin();
        String updatedAfter = Instant.now().toString();

        gtinDeleteOneService.deleteGtin(one);

        var afterSingle = syncChangesService.getGtinChanges(null, updatedAfter, 10);
        assertThat(afterSingle.getDeletedIds()).containsExactly(one);

        gtinDeleteAllService.deleteAllGtins();

        var afterBatch = syncChangesService.getGtinChanges(null, updatedAfter, 10);
        assertThat(afterBatch.getDeletedIds()).containsExactlyInAnyOrder(one, batchFirst, batchSecond);
        assertThat(afterBatch.getItems()).isEmpty();
    }

    @Test
    void shouldNotRecordDeletionWhenGtinDoesNotExist() {
        String missing = UUID.randomUUID().toString();
        String updatedAfter = Instant.now().toString();

        assertThatThrownBy(() -> gtinDeleteOneService.deleteGtin(missing))
            .isInstanceOf(DataNotFoundException.class);

        assertThat(syncChangesService.getGtinChanges(null, updatedAfter, 10).getDeletedIds()).isEmpty();
    }

    @Test
    void shouldKeepAndroidJsonAndResumeFromCursor(@Autowired WebApplicationContext context) throws Exception {
        var first = persistAndroid("org.example.first");
        var second = persistAndroid("org.example.second");
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();

        var page = mvc.perform(get("/api/v1/sync/android/changes").param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(first.getId()))
            .andExpect(jsonPath("$.items[0].name").value("Android test"))
            .andExpect(jsonPath("$.items[0].packageName").value("org.example.first"))
            .andExpect(jsonPath("$.items[0].category[0]").value("Tools"))
            .andExpect(jsonPath("$.items[0].description").value("Android description"))
            .andExpect(jsonPath("$.items[0].icon").value("android"))
            .andExpect(jsonPath("$.items[0].updatedAt").isString())
            .andExpect(jsonPath("$.hasMore").value(true))
            .andReturn();

        String cursor = JsonPath.read(page.getResponse().getContentAsString(), "$.nextCursor");
        assertThat(cursor).isNotBlank();
        mvc.perform(get("/api/v1/sync/android/changes").param("size", "1").param("cursor", cursor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(second.getId()))
            .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void shouldKeepWingetJsonAndResumeFromCursor(@Autowired WebApplicationContext context) throws Exception {
        var first = persistWinget("Vendor.First");
        var second = persistWinget("Vendor.Second");
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();

        var page = mvc.perform(get("/api/v1/sync/winget/changes").param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(first.getId()))
            .andExpect(jsonPath("$.items[0].name").value("Winget test"))
            .andExpect(jsonPath("$.items[0].description").value("Winget description"))
            .andExpect(jsonPath("$.items[0].wingetId").value("Vendor.First"))
            .andExpect(jsonPath("$.items[0].installCommand").value("winget install Vendor.First"))
            .andExpect(jsonPath("$.items[0].tags[0]").value("tools"))
            .andExpect(jsonPath("$.items[0].updatedAt").isString())
            .andExpect(jsonPath("$.hasMore").value(true))
            .andReturn();

        String cursor = JsonPath.read(page.getResponse().getContentAsString(), "$.nextCursor");
        assertThat(cursor).isNotBlank();
        mvc.perform(get("/api/v1/sync/winget/changes").param("size", "1").param("cursor", cursor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(second.getId()))
            .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void shouldExposeAndroidAndWingetDeletionsImmediatelyInTheirOwnFeeds() {
        String androidId = persistAndroid("org.example.one").getId();
        String androidBatchId = persistAndroid("org.example.batch").getId();
        String wingetId = persistWinget("Vendor.Deleted").getId();
        String updatedAfter = Instant.now().toString();

        androidDeleteOneService.deleteAndroid(androidId);
        assertThat(syncChangesService.getAndroidChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactly(androidId);

        androidDeleteAllService.deleteAllAndroids();
        wingetDeleteOneService.deleteWinget(wingetId);

        assertThat(syncChangesService.getAndroidChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactlyInAnyOrder(androidId, androidBatchId);
        assertThat(syncChangesService.getWingetChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactly(wingetId);
    }

    @Test
    void shouldKeepVehicleJsonAndResumeMileageFromCursor(@Autowired WebApplicationContext context) throws Exception {
        var car = persistCar("AA-123-AA");
        var first = persistMileage(car, 1200);
        var second = persistMileage(car, 1300);
        var mvc = MockMvcBuilders.webAppContextSetup(context).build();

        mvc.perform(get("/api/v1/sync/car/changes"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(car.getId()))
            .andExpect(jsonPath("$.items[0].name").value(car.getName()))
            .andExpect(jsonPath("$.items[0].vehicleRegistrationPlate").value("AA-123-AA"))
            .andExpect(jsonPath("$.items[0].description").value("Test sync"))
            .andExpect(jsonPath("$.items[0].updatedAt").isString());

        var page = mvc.perform(get("/api/v1/sync/car-mileage/changes").param("size", "1"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(first.getId()))
            .andExpect(jsonPath("$.items[0].carId").value(car.getId()))
            .andExpect(jsonPath("$.items[0].carName").value(car.getName()))
            .andExpect(jsonPath("$.items[0].vehicleRegistrationPlate").value(nullValue()))
            .andExpect(jsonPath("$.items[0].readingAt").value("2026-01-01T09:30:00"))
            .andExpect(jsonPath("$.items[0].odometerKm").value(1200))
            .andExpect(jsonPath("$.items[0].fuelVolumeLiters").value(25.5))
            .andExpect(jsonPath("$.items[0].fullTank").value(true))
            .andExpect(jsonPath("$.items[0].updatedAt").isString())
            .andExpect(jsonPath("$.hasMore").value(true))
            .andReturn();

        String cursor = JsonPath.read(page.getResponse().getContentAsString(), "$.nextCursor");
        assertThat(cursor).isNotBlank();
        mvc.perform(get("/api/v1/sync/car-mileage/changes").param("size", "1").param("cursor", cursor))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.items[0].id").value(second.getId()))
            .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void shouldExposeCarAndMileageDeletionsImmediatelyInTheirOwnFeeds() {
        var car = persistCar("BB-123-BB");
        String otherCarId = persistCar("CC-123-CC").getId();
        String mileageId = persistMileage(car, 1200).getId();
        String updatedAfter = Instant.now().toString();

        carMileageDeleteOneService.deleteCarMileage(mileageId);
        assertThat(syncChangesService.getCarMileageChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactly(mileageId);

        carDeleteOneService.deleteCar(car.getId());
        assertThat(syncChangesService.getCarChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactly(car.getId());

        carDeleteAllService.deleteAllCars();
        assertThat(syncChangesService.getCarChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactlyInAnyOrder(car.getId(), otherCarId);
        assertThat(syncChangesService.getCarMileageChanges(null, updatedAfter, 10).getDeletedIds())
            .containsExactly(mileageId);
    }

    private CarEntity persistCar(String plate) {
        var car = new CarEntity();
        car.setName("Car " + plate);
        car.setVehicleRegistrationPlate(plate);
        car.setDescription("Test sync");
        return carRepository.saveAndFlush(car);
    }

    private CarMileageEntity persistMileage(CarEntity car, int odometerKm) {
        var mileage = new CarMileageEntity();
        mileage.setCar(car);
        mileage.setReadingAt(LocalDateTime.of(2026, 1, 1, 9, 30));
        mileage.setOdometerKm(odometerKm);
        mileage.setFuelVolumeLiters(new BigDecimal("25.50"));
        mileage.setFullTank(true);
        return carMileageRepository.saveAndFlush(mileage);
    }

    private AndroidEntity persistAndroid(String packageName) {
        var entity = new AndroidEntity();
        entity.setName("Android test");
        entity.setPackageName(packageName);
        entity.setCategory(new ArrayList<>(List.of("Tools")));
        entity.setDescription("Android description");
        entity.setIcon("android");
        return androidRepository.saveAndFlush(entity);
    }

    private WingetEntity persistWinget(String wingetId) {
        var entity = new WingetEntity();
        entity.setName("Winget test");
        entity.setDescription("Winget description");
        entity.setWingetId(wingetId);
        entity.setInstallCommand("winget install " + wingetId);
        entity.setTags(new ArrayList<>(List.of("tools")));
        return wingetRepository.saveAndFlush(entity);
    }

    private String persistGtin() {
        GtinEntity entity = new GtinEntity();
        entity.setCode(UUID.randomUUID().toString().substring(0, 12));
        entity.setDescription("Produit de test");
        return gtinRepository.saveAndFlush(entity).getId();
    }
}
