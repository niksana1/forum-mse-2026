package com.mse.edu.forum.repo;

import com.mse.edu.forum.domain.PostEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface PostRepository extends JpaRepository<PostEntity, Long> {

	List<PostEntity> findAllByOrderByCreatedAtDescIdDesc();

	boolean existsByTitleAndIdNot(String title, Long id);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("UPDATE PostEntity p SET p.viewCount = p.viewCount + 1 WHERE p.id = :id")
	int incrementViewCount(@Param("id") Long id);
}
