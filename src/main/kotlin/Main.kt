package netology

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.runBlocking
import com.google.gson.reflect.TypeToken

val client = OkHttpClient()
val gson = com.google.gson.Gson()

suspend inline fun <reified T> get(url: String): T =
    withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string()
                ?: error("Empty response")
            gson.fromJson(body, T::class.java)
        }
    }

suspend inline fun <reified T> getList(url: String): List<T> =
    withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(url)
            .build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string() ?: error("Empty response")

            val type = object : TypeToken<List<T>>() {}.type
            gson.fromJson(body, type)
        }
    }

const val BASE_URL = "http://127.0.0.1:9999"

fun main() = runBlocking {

    val posts: List<Post> = getList("$BASE_URL/api/posts")

    val result = coroutineScope {
        posts.map { post ->
            async {

                val authorDeferred = async {
                    get<Author>("$BASE_URL/api/authors/${post.authorId}")
                }

                val commentsDeferred = async {
                    getList<Comment>(
                        "$BASE_URL/api/posts/${post.id}/comments"
                    )
                }

                val author = authorDeferred.await()
                val comments = commentsDeferred.await()

                val commentsWithAuthors = comments.map { comment ->
                    async {
                        val commentAuthor =
                            get<Author>("$BASE_URL/api/authors/${comment.authorId}")

                        CommentWithAuthor(comment, commentAuthor)
                    }
                }.awaitAll()

                PostWithAuthor(
                    post = post,
                    author = author,
                    comments = commentsWithAuthors
                )
            }
        }.awaitAll()
    }

    result.forEach { post ->
        println("POST: ${post.author.name}: ${post.post.content}")
        post.comments.forEach {
            println("  COMMENT: ${it.author.name}: ${it.comment.content}")
        }
    }
}


