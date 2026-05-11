package com.example.seckill.repository;

import com.example.seckill.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 商品数据访问层
 */
@Repository
public interface ProductRepository extends JpaRepository<Product, Long> {

    /**
     * 查找所有上架商品
     */
    List<Product> findByStatus(Integer status);

    /**
     * 根据名称模糊查询
     */
    List<Product> findByNameContaining(String name);

    /**
     * 扣减库存
     */
    @Modifying
    @Query("UPDATE Product p SET p.stock = p.stock - :quantity WHERE p.id = :productId AND p.stock >= :quantity")
    int decreaseStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    /**
     * 根据分类查询上架商品
     */
    List<Product> findByCategoryIdAndStatusOrderByCreatedAtDesc(Long categoryId, Integer status);

    /**
     * 根据多个分类查询上架商品
     */
    List<Product> findByCategoryIdInAndStatusOrderByCreatedAtDesc(List<Long> categoryIds, Integer status);

    /**
     * 查询上架商品按销量排序
     */
    List<Product> findByStatusOrderBySalesCountDesc(Integer status);

    /**
     * 增加销量
     */
    @Modifying
    @Query("UPDATE Product p SET p.salesCount = p.salesCount + :quantity WHERE p.id = :productId")
    int increaseSalesCount(@Param("productId") Long productId, @Param("quantity") Integer quantity);

    /**
     * 增加浏览量
     */
    @Modifying
    @Query("UPDATE Product p SET p.viewCount = p.viewCount + 1 WHERE p.id = :productId")
    int increaseViewCount(@Param("productId") Long productId);

    /**
     * 返还库存
     */
    @Modifying
    @Query("UPDATE Product p SET p.stock = p.stock + :quantity WHERE p.id = :productId")
    int increaseStock(@Param("productId") Long productId, @Param("quantity") Integer quantity);
}




