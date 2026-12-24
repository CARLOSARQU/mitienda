package com.mitienda.shop.repo;

import java.util.List;
import java.util.Optional;

import com.mitienda.shop.domain.Role;
import com.mitienda.shop.domain.ShopMembership;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ShopMembershipRepository extends JpaRepository<ShopMembership, Long> {

	@EntityGraph(attributePaths = "shop")
	List<ShopMembership> findByUser_Id(Long userId);

	Optional<ShopMembership> findByShop_IdAndUser_Id(Long shopId, Long userId);

	@EntityGraph(attributePaths = "user")
	List<ShopMembership> findByShop_IdAndRoleOrderByUser_IdAsc(Long shopId, Role role);

}
