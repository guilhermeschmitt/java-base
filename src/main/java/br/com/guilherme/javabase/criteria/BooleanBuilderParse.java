package br.com.guilherme.javabase.criteria;

import java.lang.reflect.Field;
import java.time.DateTimeException;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

import com.querydsl.core.BooleanBuilder;
import com.querydsl.core.types.EntityPath;
import com.querydsl.core.types.Predicate;
import com.querydsl.core.types.dsl.BooleanExpression;
import com.querydsl.core.types.dsl.BooleanPath;
import com.querydsl.core.types.dsl.DatePath;
import com.querydsl.core.types.dsl.DateTimeExpression;
import com.querydsl.core.types.dsl.EntityPathBase;
import com.querydsl.core.types.dsl.EnumPath;
import com.querydsl.core.types.dsl.ListPath;
import com.querydsl.core.types.dsl.NumberExpression;
import com.querydsl.core.types.dsl.SetPath;
import com.querydsl.core.types.dsl.SimpleExpression;
import com.querydsl.core.types.dsl.StringPath;
import com.querydsl.core.types.dsl.TimePath;

import cz.jirutka.rsql.parser.RSQLParser;
import cz.jirutka.rsql.parser.RSQLParserException;
import cz.jirutka.rsql.parser.ast.ComparisonNode;
import cz.jirutka.rsql.parser.ast.ComparisonOperator;
import cz.jirutka.rsql.parser.ast.LogicalNode;
import cz.jirutka.rsql.parser.ast.LogicalOperator;
import cz.jirutka.rsql.parser.ast.Node;

import br.com.guilherme.javabase.exception.BadRequestException;
import br.com.guilherme.javabase.exception.EnumErrorMessage;
import br.com.guilherme.javabase.exception.ErrorSeverity;

public class BooleanBuilderParse {

    private static final Set<SearchOperation> ORDERING = EnumSet.of(SearchOperation.GREATER_THAN,
            SearchOperation.GREATER_THAN_OR_EQUAL, SearchOperation.LESS_THAN, SearchOperation.LESS_THAN_OR_EQUAL);

    private static final Pattern NEXT_ITEM = Pattern.compile("\\s*,");

    private static RSQLParser parser;

    static {
        final Set<ComparisonOperator> operators = new HashSet<>();

        for (final SearchOperation op : SearchOperation.values())
            operators.add(new ComparisonOperator(op.getSymbol(), op.isMultiValue()));

        parser = new RSQLParser(operators);
    }

    BooleanBuilderParse() {
    }

    public static <E> Predicate parse(final EntityPath<E> entityPath, final String search) {
        try {
            final Node node = parseToNode(search);
            return processNode(entityPath, node);
        } catch (final RSQLParserException e) {
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER, e.getMessage());
        }
    }

    public static Node parseToNode(final String search) {
        return parser.parse(formatQuery(search));
    }

    /**
     * Se algum criterio do {@code search} usa exatamente o seletor {@code field} (sem nivel - ex.:
     * {@code active}, nao {@code group.active}). Filtro vazio ou invalido devolve false (o invalido
     * estoura depois, no {@link #parse}).
     */
    public static boolean referencesField(final String search, final String field) {
        if (search == null || search.isEmpty())
            return false;
        try {
            return referencesField(parseToNode(search), field);
        } catch (final RSQLParserException e) {
            return false;
        }
    }

    private static boolean referencesField(final Node node, final String field) {
        if (node instanceof LogicalNode logical)
            return logical.getChildren().stream().anyMatch(child -> referencesField(child, field));
        return node instanceof ComparisonNode comparison && field.equals(comparison.getSelector());
    }

    private static String formatQuery(String query) {
        if (query == null)
            return null;
        if (query.isEmpty())
            return query;

        StringBuilder delimiters = new StringBuilder("");
        for (final SearchOperation op : SearchOperation.values())
            delimiters.append("(?=").append(op.getSymbol()).append(")|");

        delimiters.deleteCharAt(delimiters.length() - 1);

        String[] nodes = query.split(delimiters.toString());

        StringBuilder sb = new StringBuilder();

        for (String node : nodes)
            sb.append(formatClause(node));

        return sb.toString();
    }

    /**
     * Tudo entre a primeira e a última aspa do trecho é literal: aspas e barras ali dentro são escapadas. Na lista
     * ({@code =in=}, {@code =nin=}, {@code =bt=}) isso vale para cada item entre aspas, separadamente.
     */
    private static String formatClause(final String clause) {
        for (final SearchOperation op : SearchOperation.values())
            if (op.isMultiValue() && clause.startsWith(op.getSymbol() + "("))
                return formatList(clause);

        final int first = clause.indexOf('"');
        final int last = clause.lastIndexOf('"');
        if (first == last)
            return clause;

        return clause.substring(0, first + 1) + escape(clause.substring(first + 1, last)) + clause.substring(last);
    }

    private static String formatList(final String clause) {
        int at = clause.indexOf('(') + 1;
        final StringBuilder out = new StringBuilder(clause.substring(0, at));
        while (at < clause.length() && clause.charAt(at) != ')') {
            final char current = clause.charAt(at);
            if (current != '"' && current != '\'') {
                out.append(current);
                at++;
                continue;
            }
            final int end = current == '"' ? closingQuote(clause, at) : clause.indexOf('\'', at + 1);
            if (end < 0)
                break; // aspa sem par: segue como veio e o parser recusa
            final String value = clause.substring(at + 1, end);
            out.append(current).append(current == '"' ? escape(value) : value).append(current);
            at = end + 1;
        }
        return out.append(clause.substring(at)).toString();
    }

    /** A aspa que fecha o item e' a seguida de virgula ou a ultima do trecho: as outras sao parte do valor. */
    private static int closingQuote(final String clause, final int opening) {
        final int last = clause.lastIndexOf('"');
        for (int at = clause.indexOf('"', opening + 1); at >= 0; at = clause.indexOf('"', at + 1))
            if (at == last || NEXT_ITEM.matcher(clause).region(at + 1, clause.length()).lookingAt())
                return at;
        return -1;
    }

    private static String escape(final String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    private static <E> Predicate processNode(final EntityPath<E> entityPath, final Node node) {
        if (node instanceof LogicalNode) {
            final LogicalNode logical = (LogicalNode) node;

            final BooleanBuilder out = new BooleanBuilder();
            if (LogicalOperator.OR.equals(logical.getOperator())) {
                for (final Node children : logical.getChildren())
                    out.or(processNode(entityPath, children));
            } else if (LogicalOperator.AND.equals(logical.getOperator())) {
                for (final Node children : logical.getChildren())
                    out.and(processNode(entityPath, children));
            }

            return out;
        } else {
            final ComparisonNode comparisonNode = (ComparisonNode) node;
            SearchableFields.check(entityPath.getType(), comparisonNode.getSelector());
            final SpecSearchCriteria spec = new SpecSearchCriteria(comparisonNode.getSelector(),
                    comparisonNode.getOperator().getSymbols(), comparisonNode.getArguments());
            final BooleanExpression expression = proccessItem(spec, entityPath);
            // Devolver null faria o BooleanBuilder descartar o criterio e a busca vir sem ele.
            if (expression == null)
                throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER,
                        "operator " + comparisonNode.getOperator().getSymbol() + " is not supported for "
                                + comparisonNode.getSelector());
            return expression;
        }
    }

    public static String[] splitNivel(final String campo) {
        return campo.split("\\.", 2);
    }

    private static <E> BooleanExpression proccessItem(final SpecSearchCriteria item, final EntityPath<E> entityPath) {
        try {
            final String[] items = splitNivel(item.getKey());
            final Field xEntityPathBase = entityPath.getClass().getField(items[0]);
            final Object xField = xEntityPathBase.get(entityPath);

            SpecSearchCriteria newItem = null;

            if (items.length > 1) {
                newItem = new SpecSearchCriteria();
                newItem.setKey(items[1]);
                newItem.setValue(item.getValue());
                newItem.setOperation(item.getOperation());
            }

            if (xField instanceof EntityPathBase && newItem != null)
                return getGenericPredicate(newItem, (EntityPathBase<?>) xField);
            else if (xField instanceof ListPath && newItem != null)
                return listPath(newItem, (ListPath<?, ?>) xField);
            else if (xField instanceof SetPath && newItem != null)
                return setPath(newItem, (SetPath<?, ?>) xField);
            else if (xField instanceof SimpleExpression)
                return processFilter((SimpleExpression<?>) xField, item.getOperation(), item.getValue());
            return null;
        } catch (final NoSuchFieldException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FIELD_NOT_FOUND, e.getMessage());
        } catch (final IllegalAccessException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Illegal access: %s", e.getMessage()));
        } catch (final IllegalArgumentException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Illegal argument: %s", e.getMessage()));
        } catch (final SecurityException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Security exception: %s", e.getMessage()));
        }
    }

    public static BooleanExpression getGenericPredicate(final SpecSearchCriteria item, final EntityPath<?> entityPath) {
        try {
            final String[] items = splitNivel(item.getKey());
            final Field xEntityPathBase = entityPath.getClass().getField(items[0]);
            final Object xField = xEntityPathBase.get(entityPath);

            SpecSearchCriteria newItem = null;

            if(items.length > 1) {
                 newItem = new SpecSearchCriteria();
                newItem.setKey(items[1]);
                newItem.setValue(item.getValue());
                newItem.setOperation(item.getOperation());
            }

            if (xField instanceof EntityPathBase && newItem != null)
                return getGenericPredicate(newItem, (EntityPathBase<?>) xField);
            else if (xField instanceof ListPath && newItem != null)
                return listPath(newItem, (ListPath<?, ?>) xField);
            else if (xField instanceof SimpleExpression)
                return processFilter((SimpleExpression<?>) xField, item.getOperation(), item.getValue());
            return null;
        } catch (final NoSuchFieldException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FIELD_NOT_FOUND, e.getMessage());
        } catch (final IllegalAccessException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Illegal access: %s", e.getMessage()));
        } catch (final IllegalArgumentException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Illegal argument: %s", e.getMessage()));
        } catch (final SecurityException e) {
            throw new BadRequestException(ErrorSeverity.FATAL, EnumErrorMessage.ERR_FILTER_PROCESSING_FAILED,
                    String.format("Security exception: %s", e.getMessage()));
        }
    }

    private static BooleanExpression listPath(final SpecSearchCriteria item, final ListPath<?, ?> xField) throws NoSuchFieldException, IllegalAccessException {
        final String[] lowLevel = splitNivel(item.getKey());

        final SimpleExpression<?> origin = xField.any();
        final Field nField = origin.getClass().getField(lowLevel[0]);
        final Object vField = nField.get(origin);

        final SpecSearchCriteria newItem = new SpecSearchCriteria();

        newItem.setKey(lowLevel[0]);

        if(lowLevel.length > 1) 
            newItem.setKey(lowLevel[1]);

        newItem.setValue(item.getValue());
        newItem.setOperation(item.getOperation());

        if(vField instanceof EntityPathBase)
            return getGenericPredicate(newItem, (EntityPathBase<?>) vField);
        else if(vField instanceof ListPath)
            return listPath(newItem, (ListPath<?,?>) xField);
        else if(vField instanceof SimpleExpression)
            return processFilter((SimpleExpression<?>) vField, item.getOperation(), item.getValue());
        return null;
    }

    private static BooleanExpression setPath(final SpecSearchCriteria item, final SetPath<?, ?> xField) throws NoSuchFieldException, IllegalAccessException {
        final String[] lowLevel = splitNivel(item.getKey());

        final SimpleExpression<?> origin = xField.any();
        final Field nField = origin.getClass().getField(lowLevel[0]);
        final Object vField = nField.get(origin);

        final SpecSearchCriteria newItem = new SpecSearchCriteria();

        newItem.setKey(lowLevel[0]);

        if(lowLevel.length > 1) 
            newItem.setKey(lowLevel[1]);

        newItem.setValue(item.getValue());
        newItem.setOperation(item.getOperation());

        if(vField instanceof EntityPathBase)
            return getGenericPredicate(newItem, (EntityPathBase<?>) vField);
        else if(vField instanceof SetPath)
            return setPath(newItem, (SetPath<?,?>) xField);
        else if(vField instanceof SimpleExpression)
            return processFilter((SimpleExpression<?>) vField, item.getOperation(), item.getValue());
        return null;
    }

    /**
     * {@code null} se o operador nao serve ao tipo (vira 400 em {@code processNode}). Valor que nao converte,
     * {@code null} numa comparacao de ordem, ou intervalo com um valor so', e' erro de quem chamou (400).
     */
    private static BooleanExpression processFilter(final SimpleExpression<?>  expression, final SearchOperation type, final List<String> list) {
        // Numero aceita um valor so' no intervalo (vira "maior ou igual"); os outros tipos precisam dos dois.
        if (type == SearchOperation.BETWEEN && list.size() < 2 && !(expression instanceof NumberExpression))
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER,
                    "=bt= requires two values");
        if (ORDERING.contains(type) && !(expression instanceof StringPath) && ProcessFilter.isNull(list.get(0)))
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER,
                    type.getSymbol() + " does not accept null");
        try {
            return toPredicate(expression, type, list);
        } catch (final DateTimeException | NumberFormatException e) {
            throw new BadRequestException(ErrorSeverity.ERROR, EnumErrorMessage.ERR_INVALID_FILTER, e.getMessage());
        }
    }

    private static BooleanExpression toPredicate(final SimpleExpression<?>  expression, final SearchOperation type, final List<String> list) {
        if(expression instanceof StringPath)
            return ProcessFilter.string((StringPath) expression, type, list);
        else if(expression instanceof NumberExpression)
            return ProcessFilter.number((NumberExpression<?>) expression, type, list);
        else if(expression instanceof BooleanPath)
            return ProcessFilter.bool((BooleanPath) expression, type, list);
        else if(expression instanceof EnumPath)
            return ProcessFilter.enums((EnumPath<?>) expression, type, list);
        else if(expression instanceof DatePath)
            return ProcessFilter.date((DatePath<? super Comparable<?>>) expression, type, list);
        else if(expression instanceof TimePath)
            return ProcessFilter.time((TimePath<? super Comparable<?>>) expression, type, list);
        else if(expression instanceof DateTimeExpression)
            return ProcessFilter.dateTime((DateTimeExpression<? super Comparable<?>>) expression, type, list);
        return null;
    }
}
