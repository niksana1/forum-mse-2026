package com.mse.edu.forum.mapper;

import com.mse.edu.forum.api.generated.model.CreateReplyRequest;
import com.mse.edu.forum.api.generated.model.ReplyResponse;
import com.mse.edu.forum.api.generated.model.UpdateReplyRequest;
import com.mse.edu.forum.domain.ReplyEntity;
import com.mse.edu.forum.repo.UserRepository;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;
import org.springframework.beans.factory.annotation.Autowired;

@Mapper(componentModel = "spring")
public abstract class ReplyMapper {

	@Autowired
	protected UserRepository userRepository;

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "modifiedAt", ignore = true)
	@Mapping(target = "postId", source = "postId")
	@Mapping(target = "content", source = "request.content", qualifiedByName = "trimmed")
	public abstract ReplyEntity toEntity(CreateReplyRequest request, Long postId);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "postId", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "modifiedAt", ignore = true)
	@Mapping(target = "content", source = "content", qualifiedByName = "trimmed")
	public abstract void applyUpdate(UpdateReplyRequest request, @MappingTarget ReplyEntity entity);

	@Mapping(target = "createdAt", source = "createdAt", qualifiedByName = "instantToOffset")
	@Mapping(target = "modifiedAt", source = "modifiedAt", qualifiedByName = "instantToOffset")
	@Mapping(target = "authorId", source = "authorId")
	@Mapping(target = "authorUsername", source = "authorId", qualifiedByName = "authorUsername")
	public abstract ReplyResponse toResponse(ReplyEntity entity);

	@Named("trimmed")
	public String trimmed(String value) {
		return value == null ? null : value.trim();
	}

	@Named("instantToOffset")
	public OffsetDateTime instantToOffset(Instant instant) {
		return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
	}

	@Named("authorUsername")
	public String authorUsername(Long authorId) {
		return authorId == null
				? null
				: userRepository.findById(authorId).map(user -> user.getUsername()).orElse(null);
	}
}
