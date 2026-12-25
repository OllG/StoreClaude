package com.store.user;

import com.store.order.OrderSummaryDto;
import java.util.List;

public record UserDetailDto(UserDto user, List<AddressDto> addresses, List<OrderSummaryDto> orders) {
}
