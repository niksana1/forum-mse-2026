package com.mse.edu.forum.service;

import com.mse.edu.forum.api.generated.model.CreatePostRequest;
import com.mse.edu.forum.api.generated.model.PostResponse;
import com.mse.edu.forum.api.generated.model.UpdatePostRequest;
import com.mse.edu.forum.domain.PostEntity;
import com.mse.edu.forum.domain.UserRole;
import com.mse.edu.forum.mapper.PostMapper;
import com.mse.edu.forum.repo.PostRepository;
import com.mse.edu.forum.security.ForumUserDetails;
import java.util.List;
import java.util.Optional;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class PostService {

	private final PostRepository postRepository;
	private final PostMapper postMapper;

	public PostService(PostRepository postRepository, PostMapper postMapper) {
		this.postRepository = postRepository;
		this.postMapper = postMapper;
	}

	@Transactional(readOnly = true)
	public List<PostResponse> findAll() {
		return postRepository.findAllByOrderByCreatedAtDescIdDesc().stream()
				.map(postMapper::toResponse)
				.toList();
	}

	@Transactional
	public Optional<PostResponse> findById(Long id) {
		if (postRepository.incrementViewCount(id) == 0) {
			return Optional.empty();
		}
		return postRepository.findById(id).map(postMapper::toResponse);
	}

	@Transactional
	public PostResponse create(CreatePostRequest request) {
		PostEntity postEntity = postMapper.toEntity(request);
		postEntity.setAuthorId(currentUser().getId());
		PostEntity saved = postRepository.save(postEntity);
		return postMapper.toResponse(saved);
	}

	@Transactional
	public Optional<PostResponse> update(Long id, UpdatePostRequest request) {
		Optional<PostEntity> existing = postRepository.findById(id);
		if (existing.isEmpty()) {
			return Optional.empty();
		}

		PostEntity entity = existing.get();
		ForumUserDetails user = currentUser();
		if (user.getDomainRole() == UserRole.USER && entity.getAuthorId() != user.getId()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Post can only be updated by its author or a privileged user");
		}

		String title = postMapper.trimmed(request.getTitle());
		if (title == null || title.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Post title must not be blank");
		}
		if (postRepository.existsByTitleAndIdNot(title, id)) {
			throw new ResponseStatusException(HttpStatus.CONFLICT, "Post title already in use");
		}

		postMapper.applyUpdate(request, entity);
		PostEntity saved = postRepository.saveAndFlush(entity);
		return Optional.of(postMapper.toResponse(saved));
	}

	private static ForumUserDetails currentUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof ForumUserDetails user)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required");
		}
		return user;
	}
}
