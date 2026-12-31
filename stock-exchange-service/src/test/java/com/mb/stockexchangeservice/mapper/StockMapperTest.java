package com.mb.stockexchangeservice.mapper;

import com.mb.stockexchangeservice.api.request.ApiStockRequest;
import com.mb.stockexchangeservice.api.response.ApiStockResponse;
import com.mb.stockexchangeservice.base.BaseUnitTest;
import com.mb.stockexchangeservice.data.entity.Stock;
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
        assertEquals(stock.getName(), result.getName());
        assertEquals(stock.getDescription(), result.getDescription());
        assertEquals(stock.getCurrentPrice(), result.getCurrentPrice());
    }

    @Test
    void map_ListOfStockToListOfApiStockResponse_ShouldSucceed() {
        // Arrange
        List<Stock> apiStockRequest = getStocks();

        // Act
        List<ApiStockResponse> result = stockMapper.map(apiStockRequest);

        // Assertions
        assertEquals(apiStockRequest.getFirst().getName(), result.getFirst().getName());
        assertEquals(apiStockRequest.getFirst().getDescription(), result.getFirst().getDescription());
        assertEquals(apiStockRequest.getFirst().getCurrentPrice(), result.getFirst().getCurrentPrice());
        assertEquals(apiStockRequest.getFirst().getId(), result.getFirst().getId());
    }

    @Test
    void map_ApiStockRequestToStock_ShouldSucceed() {
        // Arrange
        ApiStockRequest apiStockRequest = getApiStockRequest();

        // Act
        Stock result = stockMapper.map(apiStockRequest);

        // Assertions
        assertEquals(apiStockRequest.getName(), result.getName());
        assertEquals(apiStockRequest.getDescription(), result.getDescription());
        assertEquals(apiStockRequest.getCurrentPrice(), result.getCurrentPrice());
    }
}
