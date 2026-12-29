package com.personalfinance.category;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import com.personalfinance.ApiClient;
import com.personalfinance.TestcontainersConfiguration;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
        properties = "logging.level.org.hibernate.orm.jdbc.error=OFF") // expected duplicate-key failures
class CategoryIT {

    private static final ObjectMapper JSON = new ObjectMapper();

    @LocalServerPort
    private int port;

    @Test
    void newAccountHasInitialCategoriesInContractOrder() throws Exception {
        var client = ApiClient.loggedIn(port);

        var response = client.get("/api/categories");

        assertThat(response.statusCode()).isEqualTo(200);
        var categories = JSON.readTree(response.body());
        var summary = new ArrayList<String>();
        categories.forEach(c -> summary.add(c.get("type").asString() + " " + c.get("name").asString() + " "
                + c.get("color").asString() + " " + c.get("archived").asBoolean()));
        assertThat(summary).containsExactly(
                "INCOME Outras entradas #0d9488 false",
                "INCOME Salário #16a34a false",
                "EXPENSE Alimentação #ea580c false",
                "EXPENSE Educação #0891b2 false",
                "EXPENSE Lazer #db2777 false",
                "EXPENSE Moradia #2563eb false",
                "EXPENSE Outras despesas #57534e false",
                "EXPENSE Saúde #dc2626 false",
                "EXPENSE Transporte #7c3aed false");
        assertThat(categories.get(0).has("id")).isTrue();
    }

    @Test
    void createsRenamesRecolorsArchivesAndRestores() throws Exception {
        var client = ApiClient.loggedIn(port);

        var created = client.postJson("/api/categories", category("Pets", "EXPENSE", "#ABCDEF"));

        assertThat(created.statusCode()).isEqualTo(201);
        var json = JSON.readTree(created.body());
        assertThat(json.get("name").asString()).isEqualTo("Pets");
        assertThat(json.get("type").asString()).isEqualTo("EXPENSE");
        assertThat(json.get("color").asString()).isEqualTo("#abcdef");
        assertThat(json.get("archived").asBoolean()).isFalse();
        var id = json.get("id").asString();
        assertThat(find(client, id).get("name").asString()).isEqualTo("Pets");

        var updated = client.putJson("/api/categories/" + id, update("Animais", "#112233", true, 0));

        assertThat(updated.statusCode()).isEqualTo(200);
        var after = find(client, id);
        assertThat(after.get("name").asString()).isEqualTo("Animais");
        assertThat(after.get("color").asString()).isEqualTo("#112233");
        assertThat(after.get("archived").asBoolean()).isTrue();
        assertThat(after.get("type").asString()).isEqualTo("EXPENSE");

        var restored = client.putJson("/api/categories/" + id, update("Animais", "#112233", false, 1));

        assertThat(restored.statusCode()).isEqualTo(200);
        assertThat(find(client, id).get("archived").asBoolean()).isFalse();
    }

    @Test
    void namesAreUniquePerTypeIgnoringCaseAndSpaces() throws Exception {
        var client = ApiClient.loggedIn(port);
        assertThat(client.postJson("/api/categories", category("Mercado", "EXPENSE", "#112233")).statusCode())
                .isEqualTo(201);

        var duplicate = client.postJson("/api/categories", category(" mercado ", "EXPENSE", "#112233"));

        assertThat(duplicate.statusCode()).isEqualTo(409);
        assertThat(JSON.readTree(duplicate.body()).get("detail").asString())
                .isEqualTo("Já existe uma categoria com este nome. Ela pode estar arquivada.");
        assertThat(client.postJson("/api/categories", category("Mercado", "INCOME", "#112233")).statusCode())
                .isEqualTo(201);
    }

    @Test
    void uniquenessIgnoresCaseOfAccentedLetters() throws Exception {
        var client = ApiClient.loggedIn(port);

        var response = client.postJson("/api/categories", category("SAÚDE", "EXPENSE", "#112233"));

        assertThat(response.statusCode()).isEqualTo(409);
    }

    @Test
    void archivedCategoriesStillBlockTheirName() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = JSON.readTree(client.postJson("/api/categories", category("Antiga", "EXPENSE", "#112233")).body())
                .get("id").asString();
        client.putJson("/api/categories/" + id, update("Antiga", "#112233", true, 0));

        var response = client.postJson("/api/categories", category("antiga", "EXPENSE", "#112233"));

        assertThat(response.statusCode()).isEqualTo(409);
    }

    @Test
    void renamingToExistingNameConflictsButChangingOwnCaseWorks() throws Exception {
        var client = ApiClient.loggedIn(port);
        client.postJson("/api/categories", category("Mercado", "EXPENSE", "#112233"));
        var id = JSON.readTree(client.postJson("/api/categories", category("Feira", "EXPENSE", "#112233")).body())
                .get("id").asString();

        var conflict = client.putJson("/api/categories/" + id, update("MERCADO", "#112233", false, 0));
        var sameCase = client.putJson("/api/categories/" + id, update("FEIRA", "#112233", false, 0));

        assertThat(conflict.statusCode()).isEqualTo(409);
        assertThat(JSON.readTree(conflict.body()).get("detail").asString())
                .isEqualTo("Já existe uma categoria com este nome. Ela pode estar arquivada.");
        assertThat(sameCase.statusCode()).isEqualTo(200);
        assertThat(find(client, id).get("name").asString()).isEqualTo("FEIRA");
    }

    @Test
    void validatesCreateFields() throws Exception {
        var client = ApiClient.loggedIn(port);

        assertError(client.postJson("/api/categories", category("", "EXPENSE", "#112233")), "name", "Informe um nome.");
        assertError(client.postJson("/api/categories", category("   ", "EXPENSE", "#112233")), "name",
                "Informe um nome.");
        assertError(client.postJson("/api/categories", category("a".repeat(61), "EXPENSE", "#112233")), "name",
                "O nome deve ter no máximo 60 caracteres.");
        assertError(client.postJson("/api/categories", category("Ok\u0000", "EXPENSE", "#112233")), "name",
                "Remova os caracteres inválidos.");
        assertError(client.postJson("/api/categories", category("Ok2\u0007x", "EXPENSE", "#112233")), "name",
                "Remova os caracteres inválidos.");
        assertError(client.postJson("/api/categories", "{\"name\":\"Ok\",\"color\":\"#112233\"}"), "type",
                "Escolha o tipo.");
        assertError(client.postJson("/api/categories", category("Ok", "EXPENSE", "112233")), "color",
                "Escolha uma cor.");
        assertError(client.postJson("/api/categories", category("Ok", "EXPENSE", "#12345")), "color",
                "Escolha uma cor.");
        assertError(client.postJson("/api/categories", category("Ok", "EXPENSE", "#12345g")), "color",
                "Escolha uma cor.");
        assertError(client.postJson("/api/categories", "{\"name\":\"Ok\",\"type\":\"EXPENSE\"}"), "color",
                "Escolha uma cor.");
        assertThat(client.postJson("/api/categories", "{\"name\":\"Ok\",\"type\":\"OTHER\",\"color\":\"#112233\"}")
                .statusCode()).isEqualTo(400);
        assertThat(client.postJson("/api/categories", category("a".repeat(60), "EXPENSE", "#112233")).statusCode())
                .isEqualTo(201);
    }

    @Test
    void validatesUpdateFields() throws Exception {
        var client = ApiClient.loggedIn(port);
        var id = JSON.readTree(client.postJson("/api/categories", category("Base", "EXPENSE", "#112233")).body())
                .get("id").asString();
        var path = "/api/categories/" + id;

        assertError(client.putJson(path, update("", "#112233", false, 0)), "name", "Informe um nome.");
        assertError(client.putJson(path, update("a".repeat(61), "#112233", false, 0)), "name",
                "O nome deve ter no máximo 60 caracteres.");
        assertError(client.putJson(path, update("Ok\u0000", "#112233", false, 0)), "name",
                "Remova os caracteres inválidos.");
        assertError(client.putJson(path, update("Ok", "azul", false, 0)), "color", "Escolha uma cor.");
        assertError(client.putJson(path, "{\"name\":\"Ok\",\"color\":\"#112233\"}"), "archived",
                "Informe se a categoria está arquivada.");
        assertThat(client.putJson(path, "{\"name\":").statusCode()).isEqualTo(400);
        assertThat(find(client, id).get("name").asString()).isEqualTo("Base");
    }

    @Test
    void unknownCategoryAnswers404() throws Exception {
        var client = ApiClient.loggedIn(port);

        var response = client.putJson("/api/categories/" + java.util.UUID.randomUUID(),
                update("X", "#112233", false, 0));

        assertThat(response.statusCode()).isEqualTo(404);
        assertThat(JSON.readTree(response.body()).get("detail").asString()).isEqualTo("Categoria não encontrada.");
    }

    @Test
    void usersNeverSeeOrChangeEachOthersCategories() throws Exception {
        var ana = ApiClient.loggedIn(port);
        var bia = ApiClient.loggedIn(port);
        var id = JSON.readTree(ana.postJson("/api/categories", category("Só da Ana", "EXPENSE", "#112233")).body())
                .get("id").asString();

        var biaList = JSON.readTree(bia.get("/api/categories").body());
        var update = bia.putJson("/api/categories/" + id, update("Invadida", "#ffffff", true, 0));

        assertThat(biaList).hasSize(9);
        assertThat(names(biaList)).doesNotContain("Só da Ana");
        assertThat(update.statusCode()).isEqualTo(404);
        var unchanged = find(ana, id);
        assertThat(unchanged.get("name").asString()).isEqualTo("Só da Ana");
        assertThat(unchanged.get("color").asString()).isEqualTo("#112233");
        assertThat(unchanged.get("archived").asBoolean()).isFalse();
        assertThat(bia.postJson("/api/categories", category("Só da Ana", "EXPENSE", "#112233")).statusCode())
                .isEqualTo(201);
    }

    @Test
    void requiresSession() {
        var anonymous = new ApiClient(port);

        assertThat(anonymous.get("/api/categories").statusCode()).isEqualTo(401);
        assertThat(anonymous.postJson("/api/categories", category("X", "EXPENSE", "#112233")).statusCode())
                .isEqualTo(401);
        assertThat(anonymous.putJson("/api/categories/" + java.util.UUID.randomUUID(), update("X", "#112233", false, 0))
                .statusCode()).isEqualTo(401);
    }

    private static JsonNode find(ApiClient client, String id) throws Exception {
        for (var category : JSON.readTree(client.get("/api/categories").body())) {
            if (category.get("id").asString().equals(id)) {
                return category;
            }
        }
        throw new AssertionError("Category " + id + " not listed");
    }

    private static List<String> names(JsonNode categories) {
        var names = new ArrayList<String>();
        categories.forEach(c -> names.add(c.get("name").asString()));
        return names;
    }

    private static void assertError(java.net.http.HttpResponse<String> response, String field, String message)
            throws Exception {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
        assertThat(JSON.readTree(response.body()).get("errors").get(field)).as(response.body()).isNotNull();
        assertThat(JSON.readTree(response.body()).get("errors").get(field).asString()).isEqualTo(message);
    }

    private static String category(String name, String type, String color) {
        return JSON.writeValueAsString(Map.of("name", name, "type", type, "color", color));
    }

    /** {@code version} is the version of the category the form loaded. */
    private static String update(String name, String color, boolean archived, long version) {
        return JSON.writeValueAsString(Map.of("name", name, "color", color, "archived", archived, "version", version));
    }
}
