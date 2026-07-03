ALTER TABLE posts
    ADD COLUMN author_id BIGINT,
    ADD COLUMN modified_at TIMESTAMPTZ,
    ADD COLUMN view_count BIGINT NOT NULL DEFAULT 0;

ALTER TABLE replies
    ADD COLUMN author_id BIGINT,
    ADD COLUMN modified_at TIMESTAMPTZ;

UPDATE posts
SET author_id = (SELECT id FROM users WHERE username = 'admin'),
    modified_at = created_at;

UPDATE replies
SET author_id = (SELECT id FROM users WHERE username = 'admin'),
    modified_at = created_at;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM posts WHERE author_id IS NULL) THEN
        RAISE EXCEPTION 'Cannot assign an author to existing posts: seeded admin user is missing';
    END IF;

    IF EXISTS (SELECT 1 FROM replies WHERE author_id IS NULL) THEN
        RAISE EXCEPTION 'Cannot assign an author to existing replies: seeded admin user is missing';
    END IF;
END
$$;

ALTER TABLE posts
    ALTER COLUMN author_id SET NOT NULL,
    ALTER COLUMN modified_at SET NOT NULL,
    ADD CONSTRAINT fk_posts_author FOREIGN KEY (author_id) REFERENCES users (id),
    ADD CONSTRAINT uk_posts_title UNIQUE (title);

ALTER TABLE replies
    ALTER COLUMN author_id SET NOT NULL,
    ALTER COLUMN modified_at SET NOT NULL,
    ADD CONSTRAINT fk_replies_author FOREIGN KEY (author_id) REFERENCES users (id);

CREATE INDEX idx_posts_author_id ON posts (author_id);
CREATE INDEX idx_replies_author_id ON replies (author_id);
