package com.mb.brokerageprovider.mapper;

import com.mb.brokerageprovider.api.request.ApiStockRequest;
import com.mb.brokerageprovider.api.response.ApiStockResponse;
import com.mb.brokerageprovider.base.BaseUnitTest;
import com.mb.brokerageprovider.data.entity.Stock;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class StockMapperTest extends BaseUnitTest {

    StockMapper stockMapper = Mappers.getMapper(StockMapper.class);

    @Test
    void map_StockToApiStockResponse_ShouldSucceed() {
        // Arrange
        Stock stock = getStock();

        // Act
        ApiStockResponse result = stockMapper.map(stock);

        // Assertions
        assertEquals(stock.getQuantity(), result.getQuantity());
        assertEquals(stock.getProductCode(), result.getProductCode());
    }

    @Test
    void map_ListOfStockToListOfApiStockResponse_ShouldSucceed() {
        // Arrange
        List<Stock> apiStockRequest = getStocks();

        // Act
        List<ApiStockResponse> result = stockMapper.map(apiStockRequest);

        // Assertions
        assertEquals(apiStockRequest.getFirst().getQuantity(), result.getFirst().getQuantity());
        assertEquals(apiStockRequest.getFirst().getProductCode(), result.getFirst().getProductCode());
        assertEquals(apiStockRequest.getFirst().getId(), result.getFirst().getId());
    }

    @Test
    void map_ApiStockRequestToStock_ShouldSucceed() {
        // Arrange
        ApiStockRequest apiStockRequest = getApiStockRequest();

        // Act
        Stock result = stockMapper.map(apiStockRequest);

        // Assertions
        assertEquals(apiStockRequest.getQuantity(), result.getQuantity());
        assertEquals(apiStockRequest.getProductCode(), result.getProductCode());
    }
}
