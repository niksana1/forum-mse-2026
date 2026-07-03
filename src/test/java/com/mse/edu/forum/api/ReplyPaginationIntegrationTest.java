package com.mse.edu.forum.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mse.edu.forum.domain.PostEntity;
import com.mse.edu.forum.domain.ReplyEntity;
import com.mse.edu.forum.domain.UserEntity;
import com.mse.edu.forum.repo.PostRepository;
import com.mse.edu.forum.repo.ReplyRepository;
import com.mse.edu.forum.repo.UserRepository;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ReplyPaginationIntegrationTest {

	@Container
	static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
			.withDatabaseName("forum")
			.withUsername("admin")
			.withPassword("admin");

	@DynamicPropertySource
	static void configure(DynamicPropertyRegistry registry) {
		registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
		registry.add("spring.datasource.username", POSTGRES::getUsername);
		registry.add("spring.datasource.password", POSTGRES::getPassword);
		registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
		registry.add("app.jwt.secret", () -> "test-secret-with-at-least-thirty-two-characters");
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private PostRepository postRepository;

	@Autowired
	private ReplyRepository replyRepository;

	@Autowired
	private UserRepository userRepository;

	private PostEntity post;

	@BeforeEach
	void setUp() {
		replyRepository.deleteAll();
		postRepository.deleteAll();
		post = savePostWithReplies(12);
	}

	@Test
	void pageZeroReturnsFirstTenRepliesAndCorrectTotals() throws Exception {
		mockMvc.perform(get("/posts/{postId}/replies", post.getId()).queryParam("page", "0"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(10))
				.andExpect(jsonPath("$.items[0].content").value("reply-0"))
				.andExpect(jsonPath("$.items[9].content").value("reply-9"))
				.andExpect(jsonPath("$.page").value(0))
				.andExpect(jsonPath("$.size").value(10))
				.andExpect(jsonPath("$.totalItems").value(12))
				.andExpect(jsonPath("$.totalPages").value(2));

		assertEquals(0L, postRepository.findById(post.getId()).orElseThrow().getViewCount());
	}

	@Test
	void pageOneReturnsRemainingRepliesAndCorrectTotals() throws Exception {
		mockMvc.perform(get("/posts/{postId}/replies", post.getId()).queryParam("page", "1"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.items.length()").value(2))
				.andExpect(jsonPath("$.items[0].content").value("reply-10"))
				.andExpect(jsonPath("$.items[1].content").value("reply-11"))
				.andExpect(jsonPath("$.page").value(1))
				.andExpect(jsonPath("$.size").value(10))
				.andExpect(jsonPath("$.totalItems").value(12))
				.andExpect(jsonPath("$.totalPages").value(2));
	}

	@Test
	void missingPostReturnsNotFound() throws Exception {
		mockMvc.perform(get("/posts/{postId}/replies", Long.MAX_VALUE).queryParam("page", "0"))
				.andExpect(status().isNotFound());
	}

	@Test
	void negativePageReturnsBadRequest() throws Exception {
		mockMvc.perform(get("/posts/{postId}/replies", post.getId()).queryParam("page", "-1"))
				.andExpect(status().isBadRequest());
	}

	private PostEntity savePostWithReplies(int replyCount) {
		UserEntity admin = userRepository.findByUsername("admin").orElseThrow();
		PostEntity parent = new PostEntity();
		parent.setTitle("Pagination parent");
		parent.setContent("Pagination test");
		parent.setAuthorId(admin.getId());
		parent = postRepository.saveAndFlush(parent);

		Instant firstCreatedAt = Instant.parse("2026-01-01T00:00:00Z");
		for (int index = 0; index < replyCount; index++) {
			ReplyEntity reply = new ReplyEntity();
			reply.setPostId(parent.getId());
			reply.setAuthorId(admin.getId());
			reply.setContent("reply-" + index);
			reply.setCreatedAt(firstCreatedAt.plusSeconds(index));
			replyRepository.save(reply);
		}
		replyRepository.flush();
		return parent;
	}
}
