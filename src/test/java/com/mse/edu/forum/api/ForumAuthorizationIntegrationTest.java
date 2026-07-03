package com.mse.edu.forum.api;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.mse.edu.forum.domain.PostEntity;
import com.mse.edu.forum.domain.ReplyEntity;
import com.mse.edu.forum.domain.UserEntity;
import com.mse.edu.forum.domain.UserRole;
import com.mse.edu.forum.repo.PostRepository;
import com.mse.edu.forum.repo.ReplyRepository;
import com.mse.edu.forum.repo.UserRepository;
import com.mse.edu.forum.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest
@AutoConfigureMockMvc
@Testcontainers
class ForumAuthorizationIntegrationTest {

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
		registry.add("app.jwt.expiration-ms", () -> 86_400_000L);
	}

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private JwtService jwtService;

	@Autowired
	private PostRepository postRepository;

	@Autowired
	private ReplyRepository replyRepository;

	@Autowired
	private UserRepository userRepository;

	@BeforeEach
	void setUp() {
		replyRepository.deleteAll();
		postRepository.deleteAll();
		userRepository.findAll().stream()
				.filter(user -> !"admin".equals(user.getUsername()))
				.forEach(userRepository::delete);
	}

	@Test
	void ownerUserCanUpdateOwnPost() throws Exception {
		UserEntity owner = saveUser("post-owner", UserRole.USER);
		PostEntity post = savePost("Owner post", owner);

		updatePost(post, owner, "Owner updated", status().isOk())
				.andExpect(jsonPath("$.title").value("Owner updated"));
	}

	@Test
	void userCannotUpdateSomeoneElsesPost() throws Exception {
		UserEntity owner = saveUser("post-owner", UserRole.USER);
		UserEntity other = saveUser("post-other", UserRole.USER);
		PostEntity post = savePost("Protected post", owner);

		updatePost(post, other, "Forbidden update", status().isForbidden());
	}

	@Test
	void moderatorCanUpdateSomeoneElsesPost() throws Exception {
		UserEntity owner = saveUser("post-owner", UserRole.USER);
		UserEntity moderator = saveUser("post-moderator", UserRole.MODERATOR);
		PostEntity post = savePost("Moderated post", owner);

		updatePost(post, moderator, "Moderator updated", status().isOk());
	}

	@Test
	void adminCanUpdateSomeoneElsesPost() throws Exception {
		UserEntity owner = saveUser("post-owner", UserRole.USER);
		PostEntity post = savePost("Administered post", owner);

		updatePost(post, admin(), "Admin updated", status().isOk());
	}

	@Test
	void ownerUserCanUpdateOwnReply() throws Exception {
		UserEntity owner = saveUser("reply-owner", UserRole.USER);
		ReplyEntity reply = saveReply(owner);

		updateReply(reply, owner, "Owner updated reply", status().isOk())
				.andExpect(jsonPath("$.content").value("Owner updated reply"));
	}

	@Test
	void userCannotUpdateSomeoneElsesReply() throws Exception {
		UserEntity owner = saveUser("reply-owner", UserRole.USER);
		UserEntity other = saveUser("reply-other", UserRole.USER);
		ReplyEntity reply = saveReply(owner);

		updateReply(reply, other, "Forbidden reply", status().isForbidden());
	}

	@Test
	void moderatorCanUpdateSomeoneElsesReply() throws Exception {
		UserEntity owner = saveUser("reply-owner", UserRole.USER);
		UserEntity moderator = saveUser("reply-moderator", UserRole.MODERATOR);
		ReplyEntity reply = saveReply(owner);

		updateReply(reply, moderator, "Moderator reply", status().isOk());
	}

	@Test
	void adminCanUpdateSomeoneElsesReply() throws Exception {
		UserEntity owner = saveUser("reply-owner", UserRole.USER);
		ReplyEntity reply = saveReply(owner);

		updateReply(reply, admin(), "Admin reply", status().isOk());
	}

	@Test
	void onlyAdminCanMakeAnotherUserModerator() throws Exception {
		UserEntity regularUser = saveUser("regular-user", UserRole.USER);
		UserEntity moderator = saveUser("existing-moderator", UserRole.MODERATOR);
		UserEntity target = saveUser("moderator-target", UserRole.USER);

		mockMvc.perform(patch("/users/{id}/moderator", target.getId())
					.header("Authorization", bearer(regularUser)))
				.andExpect(status().isForbidden());

		mockMvc.perform(patch("/users/{id}/moderator", target.getId())
					.header("Authorization", bearer(moderator)))
				.andExpect(status().isForbidden());

		mockMvc.perform(patch("/users/{id}/moderator", target.getId())
					.header("Authorization", bearer(admin())))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.role").value("MODERATOR"));
	}

	@Test
	void duplicatePostTitleUpdateReturnsConflict() throws Exception {
		UserEntity owner = saveUser("duplicate-owner", UserRole.USER);
		savePost("Existing title", owner);
		PostEntity post = savePost("Other title", owner);

		updatePost(post, owner, "Existing title", status().isConflict());
	}

	@Test
	void blankTitleAndContentReturnBadRequest() throws Exception {
		UserEntity owner = saveUser("blank-owner", UserRole.USER);
		PostEntity post = savePost("Valid title", owner);
		ReplyEntity reply = saveReply(owner);

		updatePost(post, owner, "   ", status().isBadRequest());
		updateReply(reply, owner, "   ", status().isBadRequest());
	}

	private org.springframework.test.web.servlet.ResultActions updatePost(
			PostEntity post,
			UserEntity actor,
			String title,
			org.springframework.test.web.servlet.ResultMatcher expectedStatus)
			throws Exception {
		return mockMvc.perform(put("/posts/{id}", post.getId())
					.header("Authorization", bearer(actor))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"title":"%s","content":"Updated content"}
							""".formatted(title)))
				.andExpect(expectedStatus);
	}

	private org.springframework.test.web.servlet.ResultActions updateReply(
			ReplyEntity reply,
			UserEntity actor,
			String content,
			org.springframework.test.web.servlet.ResultMatcher expectedStatus)
			throws Exception {
		return mockMvc.perform(put("/replies/{id}", reply.getId())
					.header("Authorization", bearer(actor))
					.contentType(MediaType.APPLICATION_JSON)
					.content("""
							{"content":"%s"}
							""".formatted(content)))
				.andExpect(expectedStatus);
	}

	private UserEntity saveUser(String username, UserRole role) {
		UserEntity user = new UserEntity();
		user.setUsername(username);
		user.setRole(role);
		user.setPasswordHash("not-used-by-jwt-tests");
		return userRepository.saveAndFlush(user);
	}

	private PostEntity savePost(String title, UserEntity author) {
		PostEntity post = new PostEntity();
		post.setTitle(title);
		post.setContent("Original content");
		post.setAuthorId(author.getId());
		return postRepository.saveAndFlush(post);
	}

	private ReplyEntity saveReply(UserEntity author) {
		PostEntity post = savePost("Reply parent for " + author.getUsername(), author);
		ReplyEntity reply = new ReplyEntity();
		reply.setPostId(post.getId());
		reply.setContent("Original reply");
		reply.setAuthorId(author.getId());
		return replyRepository.saveAndFlush(reply);
	}

	private UserEntity admin() {
		return userRepository.findByUsername("admin").orElseThrow();
	}

	private String bearer(UserEntity user) {
		return "Bearer " + jwtService.createToken(user.getId(), user.getUsername(), user.getRole());
	}
}
