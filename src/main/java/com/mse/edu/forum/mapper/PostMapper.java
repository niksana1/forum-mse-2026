package com.mse.edu.forum.mapper;

import com.mse.edu.forum.api.generated.model.CreatePostRequest;
import com.mse.edu.forum.api.generated.model.PostResponse;
import com.mse.edu.forum.api.generated.model.UpdatePostRequest;
import com.mse.edu.forum.domain.PostEntity;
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
public abstract class PostMapper {

	@Autowired
	protected UserRepository userRepository;

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "modifiedAt", ignore = true)
	@Mapping(target = "viewCount", ignore = true)
	@Mapping(target = "title", source = "title", qualifiedByName = "trimmed")
	@Mapping(target = "content", source = "content", qualifiedByName = "trimmed")
	public abstract PostEntity toEntity(CreatePostRequest request);

	@Mapping(target = "id", ignore = true)
	@Mapping(target = "authorId", ignore = true)
	@Mapping(target = "createdAt", ignore = true)
	@Mapping(target = "modifiedAt", ignore = true)
	@Mapping(target = "viewCount", ignore = true)
	@Mapping(target = "title", source = "title", qualifiedByName = "trimmed")
	@Mapping(target = "content", source = "content", qualifiedByName = "trimmed")
	public abstract void applyUpdate(UpdatePostRequest request, @MappingTarget PostEntity entity);

	@Mapping(target = "createdAt", source = "createdAt", qualifiedByName = "instantToOffset")
	@Mapping(target = "modifiedAt", source = "modifiedAt", qualifiedByName = "instantToOffset")
	@Mapping(target = "authorId", source = "authorId")
	@Mapping(target = "authorUsername", source = "authorId", qualifiedByName = "authorUsername")
	@Mapping(target = "viewCount", source = "viewCount")
	public abstract PostResponse toResponse(PostEntity entity);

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
