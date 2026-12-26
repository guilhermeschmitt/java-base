package br.com.guilherme.javabase.criteria;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.context.i18n.LocaleContextHolder;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;

/** Montagem do predicado sem banco: texto entre aspas, colecoes, tipos e campos recusados. */
class BooleanBuilderParseTest {

    @BeforeAll
    static void english() {
        LocaleContextHolder.setLocale(java.util.Locale.ENGLISH);
    }

    @AfterAll
    static void reset() {
        LocaleContextHolder.resetLocaleContext();
    }

    private static String parse(final String search) {
        return BooleanBuilderParse.parse(QFixture.fixture, search).toString();
    }

    private static void rejected(final String search, final EnumErrorMessage reason) {
        final BadRequestException error = assertThrows(BadRequestException.class, () -> parse(search));
        assertTrue(error.getMessage().startsWith(reason.getMessage()), error.getMessage());
    }

    /** Valor de um seletor de texto como chega a' consulta. */
    private static Object argument(final String search) {
        return BooleanBuilderParse.parseToNode(search) instanceof cz.jirutka.rsql.parser.ast.ComparisonNode node
                ? node.getArguments()
                : null;
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            name=="a b"       | a b
            name=="a;b,c"     | a;b,c
            name=="a>=b"      | a>=b
            name=="x==y"      | x==y
            name=="say "hi" now" | say "hi" now
            name=="TV 32""      | TV 32"
            name=="c:\\dir"   | c:\\dir
            name=='it "is"'   | it "is"
            name==plain       | plain
            """)
    void quotedValueArrivesAsTyped(final String search, final String expected) {
        assertEquals(java.util.List.of(expected), argument(search));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            name=="say "hi""  | say "hi"
            name=="12" x 8""  | 12" x 8"
            name=="ab\\\\"      | ab\\\\
            """)
    void everyQuoteAndBackslashIsKept(final String search, final String expected) {
        assertEquals(java.util.List.of(expected), argument(search));
    }

    @Test
    void quotedValuesInAListStaySeparate() {
        assertEquals(java.util.List.of("a", "b"), argument("name=in=(\"a\",\"b\")"));
    }

    /** Cada linha: o filtro e os valores esperados, separados por {@code ¦}. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', quoteCharacter = '`', textBlock = """
            name=in=("a,b","c")             | a,b¦c
            name=nin=("a","b")              | a¦b
            name=in=( "a" , "b" )           | a¦b
            name=in=("a",b)                 | a¦b
            name=in=(a,"b;c")               | a¦b;c
            name=in=('a,b','c')             | a,b¦c
            name=in=('say "x"',b)           | say "x"¦b
            name=in=("say "hi" now","b")    | say "hi" now¦b
            name=in=("TV 32"","(x)")        | TV 32"¦(x)
            name=in=("a (12")","b")         | a (12")¦b
            name=in=("c:\\dir","")          | c:\\dir¦
            name=in=("a")                   | a
            name=in="a"                     | a
            name=bt=("a","b")               | a¦b
            name=in=("a","b");items.name==x | a¦b
            """)
    void eachValueOfAListIsQuotedOnItsOwn(final String search, final String expected) {
        final var node = BooleanBuilderParse.parseToNode(search);
        final var first = node instanceof cz.jirutka.rsql.parser.ast.LogicalNode logical
                ? logical.getChildren().get(0)
                : node;

        assertEquals(java.util.List.of(expected.split("¦", -1)),
                ((cz.jirutka.rsql.parser.ast.ComparisonNode) first).getArguments());
    }

    @ParameterizedTest
    @ValueSource(strings = { "name=in=(\"a)", "name=in=(\"a\",\"b)", "name=in=(\"a\",)" })
    void brokenQuotedListIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @Test
    void collectionIsSearchedThroughAField() {
        assertTrue(parse("items.name==a").contains("any(fixture.items).name"));
        assertTrue(parse("tags.name==a").contains("any(fixture.tags).name"));
        assertTrue(parse("parent.items.name==a").contains("any(fixture.parent.items).name"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "labels==a", "items==1" })
    void collectionComparedDirectlyIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @Test
    void collectionInsideAListFiltersTheInnerField() {
        assertTrue(parse("items.parts.label==a").contains("parts"), parse("items.parts.label==a"));
    }

    @Test
    void collectionInsideASetFiltersTheInnerField() {
        assertTrue(parse("tags.extras.label==a").contains("extras"), parse("tags.extras.label==a"));
    }

    @ParameterizedTest
    @ValueSource(strings = { "items.extras.label==a", "tags.parts.label==a", "parent.tags.name==a" })
    void mixedNestedCollectionsAreSearchable(final String search) {
        assertTrue(parse(search).contains("any("), search);
    }

    /** Cada colecao do caminho vira um {@code any} proprio, sobre a colecao de dentro. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            items.parts.label==a  | any(any(fixture.items).parts).label
            tags.extras.label==a  | any(any(fixture.tags).extras).label
            items.extras.label==a | any(any(fixture.items).extras).label
            tags.parts.label==a   | any(any(fixture.tags).parts).label
            parent.tags.name==a   | any(fixture.parent.tags).name
            """)
    void nestedCollectionsFilterTheInnerField(final String search, final String path) {
        assertTrue(parse(search).contains(path), parse(search));
    }

    @ParameterizedTest
    @ValueSource(strings = { "missing==1", "parent.missing==1" })
    void listedFieldThatDoesNotExistIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_FIELD_NOT_FOUND);
    }

    @ParameterizedTest
    @ValueSource(strings = { "syncedAt==null", "parent.code==1", "id==1;unknown==2" })
    void undeclaredFieldIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_FIELD_NOT_ALLOWED);
    }

    /** UUID nao tem operador. */
    @Test
    void unsupportedTypeIsRefused() {
        rejected("code==1", EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @ParameterizedTest
    @ValueSource(strings = { "doubleValue==1.5", "floatValue>1", "shortValue=in=(1,2)" })
    void otherNumberTypesCanBeFiltered(final String search) {
        assertTrue(parse(search).contains("1"), parse(search));
    }

    /** Tipo numerico sem conversao responde 400 em vez de comparar com null. */
    @ParameterizedTest
    @ValueSource(strings = { "bigValue==1", "bigValue>1", "bigValue=in=(1,2)", "bigValue=bt=(1,2)",
            "shortValue==40000", "doubleValue==x" })
    void numberThatCannotBeConvertedIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @ParameterizedTest
    @ValueSource(strings = { "shortValue=bt=(1,5,10)", "doubleValue=bt=(1,2,3,4)", "items.name=bt=(a,b,c)" })
    void betweenWithMoreThanTwoValuesIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @ParameterizedTest
    @ValueSource(strings = { "name==a)", "name=xx=a", "name=in=()", "name==a;", "==a" })
    void malformedFilterIsRefused(final String search) {
        rejected(search, EnumErrorMessage.ERR_INVALID_FILTER);
    }

    @Test
    void referencesFieldLooksForTheExactSelector() {
        assertTrue(BooleanBuilderParse.referencesField("name==a,(id>1;active==false)", "active"));
        assertFalse(BooleanBuilderParse.referencesField("group.active==false", "active"));
        assertFalse(BooleanBuilderParse.referencesField("name==active", "active"));
        assertFalse(BooleanBuilderParse.referencesField("(active==", "active"));
        assertFalse(BooleanBuilderParse.referencesField("", "active"));
        assertFalse(BooleanBuilderParse.referencesField(null, "active"));
    }

    @Test
    void unknownOperatorSymbolIsNotAnOperation() {
        for (final SearchOperation operation : SearchOperation.values()) {
            assertEquals(operation, SearchOperation.fromSymbol(operation.getValue()));
        }
        assertThrows(IllegalArgumentException.class, () -> SearchOperation.fromSymbol("=xx="));
    }
}
