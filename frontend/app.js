"use strict";

const API_BASE_URL = "";
const TOKEN_KEY = "forum.jwt";

const state = {
  token: localStorage.getItem(TOKEN_KEY),
  user: null,
  currentPost: null,
  replyPage: 0,
};

const $ = (selector) => document.querySelector(selector);

class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

class NetworkError extends Error {}

function decodeJwt(token) {
  try {
    const encoded = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
    const payload = JSON.parse(decodeURIComponent(atob(encoded.padEnd(Math.ceil(encoded.length / 4) * 4, "=")).split("").map((char) => `%${char.charCodeAt(0).toString(16).padStart(2, "0")}`).join("")));
    return { id: Number(payload.uid), username: payload.sub, role: payload.role, expiresAt: payload.exp * 1000 };
  } catch {
    return null;
  }
}

function restoreSession() {
  state.user = state.token ? decodeJwt(state.token) : null;
  if (!state.user || (state.user.expiresAt && state.user.expiresAt <= Date.now())) {
    clearSession();
  }
}

function clearSession() {
  state.token = null;
  state.user = null;
  localStorage.removeItem(TOKEN_KEY);
}

async function api(path, options = {}) {
  const headers = { Accept: "application/json", ...(options.headers || {}) };
  if (options.body !== undefined) headers["Content-Type"] = "application/json";
  if (state.token) headers.Authorization = `Bearer ${state.token}`;

  let response;
  try {
    response = await fetch(`${API_BASE_URL}${path}`, {
      method: options.method || "GET",
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
    });
  } catch {
    throw new NetworkError("Cannot reach the forum server.");
  }

  const responseText = await response.text();
  let payload = null;
  if (responseText) {
    try { payload = JSON.parse(responseText); } catch { payload = responseText; }
  }
  if (!response.ok) {
    const fallback = {
      400: "Please check the submitted information.",
      401: "Please log in and try again.",
      403: "You are not allowed to perform this action.",
      404: "The requested item was not found.",
      409: "That value is already in use.",
    }[response.status] || "The server could not complete the request.";
    const apiMessage = typeof payload === "object"
      ? payload?.detail || payload?.message || payload?.error
      : payload;
    throw new ApiError(response.status, `HTTP ${response.status}: ${apiMessage || fallback}`);
  }
  return response.status === 204 ? null : payload;
}

function showMessage(message, type = "info") {
  const element = $("#message");
  element.textContent = message;
  element.className = `message ${type}`;
  window.scrollTo({ top: 0, behavior: "smooth" });
}

function clearMessage() {
  $("#message").className = "message hidden";
  $("#message").textContent = "";
}

function friendlyError(error) {
  if (error instanceof NetworkError) return error.message;
  return error.message || "Something went wrong.";
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>'"]/g, (character) => ({
    "&": "&amp;", "<": "&lt;", ">": "&gt;", "'": "&#39;", '"': "&quot;",
  })[character]);
}

function formatDateTime(value) {
  if (!value) return "—";
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return "—";
  const twoDigits = (number) => String(number).padStart(2, "0");
  return `${twoDigits(date.getDate())}.${twoDigits(date.getMonth() + 1)}.${twoDigits(date.getFullYear() % 100)}, ${twoDigits(date.getHours())}:${twoDigits(date.getMinutes())}`;
}

function formatAuthor(authorUsername, authorId) {
  return `${escapeHtml(authorUsername?.trim() || "User")} #${escapeHtml(authorId)}`;
}

function canEdit(authorId) {
  return Boolean(state.user && (["ADMIN", "MODERATOR"].includes(state.user.role) || state.user.id === Number(authorId)));
}

function renderNavigation() {
  const loggedIn = Boolean(state.user);
  $("#current-user").textContent = loggedIn ? `${state.user.username} | ${state.user.role}` : "Browsing as guest";
  $("#logout-button").classList.toggle("hidden", !loggedIn);
  $("#admin-nav").classList.toggle("hidden", state.user?.role !== "ADMIN");
}

function renderSession() {
  const loggedIn = Boolean(state.user);
  renderNavigation();
  $("#auth-section").classList.toggle("hidden", loggedIn);
  $("#topics-heading").textContent = loggedIn ? "Topics" : "Latest topics";
  $("#show-create-button").classList.toggle("hidden", !loggedIn);
  $("#create-reply-form").classList.toggle("hidden", !loggedIn || !state.currentPost);
  $("#reply-login-hint").classList.toggle("hidden", loggedIn || !state.currentPost);
}

async function loadPosts() {
  const container = $("#post-list");
  container.innerHTML = '<div class="empty">Loading topics…</div>';
  try {
    const posts = await api("/posts");
    if (!posts.length) {
      container.innerHTML = '<div class="empty">No topics yet. Start the first conversation.</div>';
      return;
    }
    container.innerHTML = posts.map((post) => `
      <a class="topic-card" href="#post/${post.id}">
        <h2>${escapeHtml(post.title)}</h2>
        <div class="meta">
          <span>${formatAuthor(post.authorUsername, post.authorId)}</span><span>Created ${formatDateTime(post.createdAt)}</span>
          <span>Updated ${formatDateTime(post.modifiedAt)}</span><span>${post.viewCount} views</span>
        </div>
      </a>`).join("");
  } catch (error) {
    container.innerHTML = `<div class="empty">${escapeHtml(friendlyError(error))}</div>`;
  }
}

function renderPost(post) {
  state.currentPost = post;
  $("#post-detail").innerHTML = `
    <h1>${escapeHtml(post.title)}</h1>
    <div class="meta">
      <span>${formatAuthor(post.authorUsername, post.authorId)}</span><span>Created ${formatDateTime(post.createdAt)}</span>
      <span>Updated ${formatDateTime(post.modifiedAt)}</span><span>${post.viewCount} views</span>
    </div>
    <p class="topic-content">${escapeHtml(post.content)}</p>
    <div class="topic-actions">${canEdit(post.authorId) ? '<button id="edit-post-button" type="button">Edit topic</button>' : ""}</div>`;
  $("#edit-post-button")?.addEventListener("click", showPostEditor);
  renderSession();
}

async function openPost(id) {
  clearMessage();
  $("#list-view").classList.add("hidden");
  $("#detail-view").classList.remove("hidden");
  $("#post-detail").innerHTML = '<div class="empty">Loading topic…</div>';
  try {
    renderPost(await api(`/posts/${id}`));
    state.replyPage = 0;
    await loadReplies(0);
  } catch (error) {
    showMessage(friendlyError(error), "error");
    if (error.status === 404) showList();
  }
}

async function loadReplies(page) {
  if (!state.currentPost) return;
  const container = $("#reply-list");
  container.innerHTML = '<div class="empty">Loading replies…</div>';
  try {
    const result = await api(`/posts/${state.currentPost.id}/replies?page=${page}`);
    state.replyPage = result.page;
    $("#reply-total").textContent = `${result.totalItems} total`;
    container.innerHTML = result.items.length ? result.items.map((reply) => `
      <article class="reply">
        <div class="reply-head">
          <div class="meta"><span>${formatAuthor(reply.authorUsername, reply.authorId)}</span><span>${formatDateTime(reply.createdAt)}</span><span>Updated ${formatDateTime(reply.modifiedAt)}</span></div>
          ${canEdit(reply.authorId) ? `<button class="text-button edit-reply" data-reply-id="${reply.id}" data-content="${escapeHtml(reply.content)}" type="button">Edit</button>` : ""}
        </div>
        <p class="reply-content">${escapeHtml(reply.content)}</p>
      </article>`).join("") : '<div class="empty">No replies yet.</div>';

    document.querySelectorAll(".edit-reply").forEach((button) => button.addEventListener("click", () => editReply(button.dataset.replyId, button.dataset.content)));
    $("#reply-pagination").innerHTML = `
      <button id="previous-page" class="secondary" type="button" ${result.page <= 0 ? "disabled" : ""}>Previous</button>
      <span>Page ${result.page + 1} of ${Math.max(result.totalPages, 1)}</span>
      <button id="next-page" class="secondary" type="button" ${result.page + 1 >= result.totalPages ? "disabled" : ""}>Next</button>`;
    $("#previous-page").addEventListener("click", () => loadReplies(result.page - 1));
    $("#next-page").addEventListener("click", () => loadReplies(result.page + 1));
  } catch (error) {
    container.innerHTML = `<div class="empty">${escapeHtml(friendlyError(error))}</div>`;
  }
}

function showForumView() {
  $("#admin-view").classList.add("hidden");
  $("#forum-view").classList.remove("hidden");
}

function showAdminView() {
  if (state.user?.role !== "ADMIN") {
    showList();
    showMessage("Admin access required.", "error");
    return;
  }
  clearMessage();
  $("#forum-view").classList.add("hidden");
  $("#admin-view").classList.remove("hidden");
}

function showList() {
  state.currentPost = null;
  history.replaceState(null, "", location.pathname);
  showForumView();
  $("#detail-view").classList.add("hidden");
  $("#edit-post-form").classList.add("hidden");
  $("#list-view").classList.remove("hidden");
  renderSession();
  loadPosts();
}

function showPostEditor() {
  const form = $("#edit-post-form");
  form.elements.title.value = state.currentPost.title;
  form.elements.content.value = state.currentPost.content;
  form.classList.remove("hidden");
  form.scrollIntoView({ behavior: "smooth" });
}

async function editReply(id, oldContent) {
  const content = window.prompt("Edit reply", oldContent);
  if (content === null) return;
  try {
    await api(`/replies/${id}`, { method: "PUT", body: { content } });
    showMessage("Reply updated.", "success");
    await loadReplies(state.replyPage);
  } catch (error) {
    showMessage(friendlyError(error), "error");
  }
}

$("#login-form").addEventListener("submit", async (event) => {
  event.preventDefault(); clearMessage();
  const form = event.currentTarget;
  const values = new FormData(form);
  try {
    const result = await api("/auth/login", { method: "POST", body: { username: values.get("username"), password: values.get("password") } });
    if (!result?.accessToken) throw new Error("Login response did not include an access token.");
    const user = decodeJwt(result.accessToken);
    if (!user) throw new Error("Login succeeded, but the returned access token could not be read.");
    state.token = result.accessToken;
    state.user = user;
    localStorage.setItem(TOKEN_KEY, state.token);
    renderSession(); form.reset();
    if (state.currentPost) renderPost(state.currentPost);
    showMessage(`Welcome, ${state.user.username}.`, "success");
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

$("#register-form").addEventListener("submit", async (event) => {
  event.preventDefault(); clearMessage();
  const form = event.currentTarget;
  const values = new FormData(form);
  const body = { username: values.get("username"), password: values.get("password") };
  if (values.get("email")) body.email = values.get("email");
  try {
    await api("/auth/register", { method: "POST", body });
    form.reset();
    const loginForm = $("#login-form");
    if (loginForm) loginForm.elements.username.value = body.username;
    showMessage("Account created. You can log in now.", "success");
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

$("#logout-button").addEventListener("click", () => {
  clearSession();
  $("#promote-form").reset();
  renderSession();
  showList();
  showMessage("You have been logged out.", "success");
});

$("#show-create-button").addEventListener("click", () => $("#create-post-form").classList.remove("hidden"));
$("[data-close-form]").addEventListener("click", () => $("#create-post-form").classList.add("hidden"));
$("[data-cancel-edit]").addEventListener("click", () => $("#edit-post-form").classList.add("hidden"));
$("#back-button").addEventListener("click", showList);

$("#create-post-form").addEventListener("submit", async (event) => {
  event.preventDefault(); clearMessage();
  const form = event.currentTarget;
  const values = new FormData(form);
  try {
    await api("/posts", { method: "POST", body: { title: values.get("title"), content: values.get("content") } });
    form.reset();
    form.classList.add("hidden");
    await loadPosts();
    showMessage("Topic created.", "success");
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

$("#edit-post-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const values = new FormData(form);
  try {
    const post = await api(`/posts/${state.currentPost.id}`, { method: "PUT", body: { title: values.get("title"), content: values.get("content") } });
    renderPost(post); form.classList.add("hidden");
    showMessage("Topic updated.", "success");
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

$("#create-reply-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const values = new FormData(form);
  try {
    await api(`/posts/${state.currentPost.id}/replies`, { method: "POST", body: { content: values.get("content") } });
    form.reset(); showMessage("Reply posted.", "success");
    await loadReplies(state.replyPage);
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

$("#promote-form").addEventListener("submit", async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const userId = new FormData(form).get("userId");
  try {
    const user = await api(`/users/${userId}/moderator`, { method: "PATCH" });
    form.reset(); showMessage(`${user.username} is now a moderator.`, "success");
  } catch (error) { showMessage(friendlyError(error), "error"); }
});

function route() {
  if (location.hash === "#admin") {
    showAdminView();
    return;
  }
  const match = location.hash.match(/^#post\/(\d+)$/);
  if (match) {
    showForumView();
    openPost(match[1]);
  } else {
    showList();
  }
}

window.addEventListener("hashchange", route);
restoreSession();
renderSession();
route();
