package com.mitienda.sales.web;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import com.mitienda.sales.domain.PaymentMethod;
import com.mitienda.sales.domain.PaymentType;
import com.mitienda.sales.domain.Sale;
import com.mitienda.sales.domain.SaleItem;
import com.mitienda.sales.service.SaleHistoryView;
import com.mitienda.sales.service.SaleService;
import com.mitienda.sales.service.SaleService.ItemRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/shops/{shopId}/sales")
public class SaleController {

	private final SaleService saleService;

	public SaleController(SaleService saleService) {
		this.saleService = saleService;
	}

	@GetMapping
	public List<SaleHistoryResponse> listSales(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@RequestParam(required = false) String from, @RequestParam(required = false) String to) {
		long userId = Long.parseLong(jwt.getSubject());
		return saleService.history(userId, shopId, from, to).stream()
				.map(SaleController::toHistoryResponse)
				.toList();
	}

	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public SaleResponse createSale(@AuthenticationPrincipal Jwt jwt, @PathVariable long shopId,
			@Valid @RequestBody SaleBody body) {
		long userId = Long.parseLong(jwt.getSubject());
		Sale sale = saleService.create(userId, shopId, body.paymentType(), body.paymentMethod(), body.customerId(),
				toRequests(body.items()), body.note());
		return toResponse(sale);
	}

	private static List<ItemRequest> toRequests(List<ItemBody> items) {
		return items.stream().map(item -> new ItemRequest(item.productId(), item.quantity())).toList();
	}

	private static SaleResponse toResponse(Sale sale) {
		Long cashSessionId = sale.getCashSession() == null ? null : sale.getCashSession().getId();
		List<ItemResponse> items = sale.getItems().stream()
				.map(SaleController::toItemResponse)
				.toList();
		String paymentMethod = (sale.getPaymentMethod() == null) ? null : sale.getPaymentMethod().name();
		return new SaleResponse(sale.getId(), sale.getTotal(), sale.getPaymentType().name(), paymentMethod,
				cashSessionId, sale.getCreatedAt(), items);
	}

	private static ItemResponse toItemResponse(SaleItem item) {
		return new ItemResponse(item.getProduct().getId(), item.getProductName(), item.getUnitPrice(),
				item.getQuantity(), item.getSubtotal());
	}

	private static SaleHistoryResponse toHistoryResponse(SaleHistoryView sale) {
		List<ItemResponse> items = sale.items().stream()
				.map(item -> new ItemResponse(item.productId(), item.productName(), item.unitPrice(),
						item.quantity(), item.subtotal()))
				.toList();
		return new SaleHistoryResponse(sale.id(), sale.total(), sale.paymentType(), sale.paymentMethod(),
				sale.cashSessionId(), sale.customerId(), sale.customerName(), sale.soldByFullName(), sale.note(),
				sale.createdAt(), items);
	}

	public record SaleResponse(long id, BigDecimal total, String paymentType, String paymentMethod,
			Long cashSessionId, Instant createdAt, List<ItemResponse> items) {
	}

	public record SaleHistoryResponse(long id, BigDecimal total, String paymentType, String paymentMethod,
			Long cashSessionId, Long customerId, String customerName, String soldByFullName, String note,
			Instant createdAt, List<ItemResponse> items) {
	}

	public record ItemResponse(long productId, String productName, BigDecimal unitPrice, BigDecimal quantity,
			BigDecimal subtotal) {
	}

	public record SaleBody(PaymentType paymentType, PaymentMethod paymentMethod, Long customerId,
			@NotEmpty List<@Valid ItemBody> items, String note) {
	}

	public record ItemBody(@NotNull Long productId, @NotNull @DecimalMin(value = "0.001") BigDecimal quantity) {
	}

}
