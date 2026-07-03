package com.mse.edu.forum.service;

import com.mse.edu.forum.api.generated.model.CreateReplyRequest;
import com.mse.edu.forum.api.generated.model.ReplyPageResponse;
import com.mse.edu.forum.api.generated.model.ReplyResponse;
import com.mse.edu.forum.api.generated.model.UpdateReplyRequest;
import com.mse.edu.forum.domain.ReplyEntity;
import com.mse.edu.forum.domain.UserRole;
import com.mse.edu.forum.mapper.ReplyMapper;
import com.mse.edu.forum.repo.PostRepository;
import com.mse.edu.forum.repo.ReplyRepository;
import com.mse.edu.forum.security.ForumUserDetails;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ReplyService {
	private static final int PAGE_SIZE = 10;

	private final ReplyRepository replyRepository;
	private final PostRepository postRepository;
	private final ReplyMapper replyMapper;

	public ReplyService(ReplyRepository replyRepository, PostRepository postRepository, ReplyMapper replyMapper) {
		this.replyRepository = replyRepository;
		this.postRepository = postRepository;
		this.replyMapper = replyMapper;
	}

	@Transactional(readOnly = true)
	public ReplyPageResponse findByPostId(Long postId, Integer page) {
		if (!postRepository.existsById(postId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
		}
		int pageNumber = page == null ? 0 : page;
		if (pageNumber < 0) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page must not be negative");
		}

		Page<ReplyEntity> result =
				replyRepository.findByPostIdOrderByCreatedAtAsc(postId, PageRequest.of(pageNumber, PAGE_SIZE));
		ReplyPageResponse response = new ReplyPageResponse();
		response.setItems(result.getContent().stream().map(replyMapper::toResponse).toList());
		response.setPage(pageNumber);
		response.setSize(PAGE_SIZE);
		response.setTotalItems(result.getTotalElements());
		response.setTotalPages(result.getTotalPages());
		return response;
	}

	@Transactional(readOnly = true)
	public Optional<ReplyResponse> findById(Long id) {
		return replyRepository.findById(id).map(replyMapper::toResponse);
	}

	@Transactional
	public ReplyResponse create(Long postId, CreateReplyRequest request) {
		if (!postRepository.existsById(postId)) {
			throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Post not found");
		}
		ReplyEntity entity = replyMapper.toEntity(request, postId);
		entity.setAuthorId(currentUser().getId());
		ReplyEntity saved = replyRepository.save(entity);
		return replyMapper.toResponse(saved);
	}

	@Transactional
	public Optional<ReplyResponse> update(Long id, UpdateReplyRequest request) {
		Optional<ReplyEntity> existing = replyRepository.findById(id);
		if (existing.isEmpty()) {
			return Optional.empty();
		}

		ReplyEntity entity = existing.get();
		ForumUserDetails user = currentUser();
		if (user.getDomainRole() == UserRole.USER && entity.getAuthorId() != user.getId()) {
			throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reply can only be updated by its author or a privileged user");
		}

		String content = replyMapper.trimmed(request.getContent());
		if (content == null || content.isBlank()) {
			throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reply content must not be blank");
		}

		replyMapper.applyUpdate(request, entity);
		ReplyEntity saved = replyRepository.saveAndFlush(entity);
		return Optional.of(replyMapper.toResponse(saved));
	}

	private static ForumUserDetails currentUser() {
		Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
		if (authentication == null || !(authentication.getPrincipal() instanceof ForumUserDetails user)) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required");
		}
		return user;
	}
}
