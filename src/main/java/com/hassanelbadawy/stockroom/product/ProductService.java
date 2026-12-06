package com.hassanelbadawy.stockroom.product;

import java.util.Locale;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import com.hassanelbadawy.stockroom.common.ConflictException;
import com.hassanelbadawy.stockroom.common.NotFoundException;
import com.hassanelbadawy.stockroom.common.PageResponse;
import com.hassanelbadawy.stockroom.product.dto.ProductRequest;
import com.hassanelbadawy.stockroom.product.dto.ProductResponse;
import com.hassanelbadawy.stockroom.stock.StockLevel;
import com.hassanelbadawy.stockroom.stock.StockLevelRepository;

@Service
public class ProductService {

    private final ProductRepository products;
    private final StockLevelRepository levels;

    public ProductService(ProductRepository products, StockLevelRepository levels) {
        this.products = products;
        this.levels = levels;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> list(String search, Boolean active, int page, int size) {
        Page<Product> result = products.findAll(filter(search, active),
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));
        return PageResponse.from(result, ProductResponse::from);
    }

    @Transactional(readOnly = true)
    public ProductResponse get(Long id) {
        return ProductResponse.from(requireProduct(id));
    }

    /**
     * Creates the product and its stock row together, so "every product has a
     * level" is true from the first commit instead of after a lazy repair.
     */
    @Transactional
    public ProductResponse create(ProductRequest request) {
        String sku = Product.normaliseSku(request.sku());
        if (products.existsBySku(sku)) {
            throw new ConflictException("SKU " + sku + " already exists");
        }

        Product product = products.save(Product.create(sku, request.name(), request.description(),
                request.unitPrice(), request.reorderLevel()));
        levels.save(StockLevel.empty(product));

        return ProductResponse.from(product);
    }

    @Transactional
    public ProductResponse update(Long id, ProductRequest request) {
        Product product = requireProduct(id);
        String sku = Product.normaliseSku(request.sku());

        if (!product.getSku().equals(sku) && products.existsBySku(sku)) {
            throw new ConflictException("SKU " + sku + " already exists");
        }

        product.updateDetails(sku, request.name(), request.description(), request.unitPrice(),
                request.reorderLevel());
        return ProductResponse.from(product);
    }

    @Transactional
    public void deactivate(Long id) {
        requireProduct(id).deactivate();
    }

    private Product requireProduct(Long id) {
        return products.findById(id).orElseThrow(() -> new NotFoundException("No product with id " + id));
    }

    private Specification<Product> filter(String search, Boolean active) {
        Specification<Product> spec = (root, query, cb) -> cb.conjunction();

        if (StringUtils.hasText(search)) {
            String like = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), like),
                    cb.like(cb.lower(root.get("sku")), like)));
        }
        if (active != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("active"), active));
        }
        return spec;
    }
}
