// Generated from CParser.g by ANTLR 4.13.2

  package parser;

import org.antlr.v4.runtime.tree.ParseTreeVisitor;

/**
 * This interface defines a complete generic visitor for a parse tree produced
 * by {@link CParser}.
 *
 * @param <T> The return type of the visit operation. Use {@link Void} for
 * operations with no return type.
 */
public interface CParserVisitor<T> extends ParseTreeVisitor<T> {
	/**
	 * Visit a parse tree produced by {@link CParser#program}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitProgram(CParser.ProgramContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#translation_unit}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitTranslation_unit(CParser.Translation_unitContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#external_declaration}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitExternal_declaration(CParser.External_declarationContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#function_definition}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitFunction_definition(CParser.Function_definitionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#primary_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitPrimary_expression(CParser.Primary_expressionContext ctx);
	/**
	 * Visit a parse tree produced by the {@code struct_field_access}
	 * labeled alternative in {@link CParser#postfix_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitStruct_field_access(CParser.Struct_field_accessContext ctx);
	/**
	 * Visit a parse tree produced by the {@code function_call}
	 * labeled alternative in {@link CParser#postfix_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitFunction_call(CParser.Function_callContext ctx);
	/**
	 * Visit a parse tree produced by the {@code decrement}
	 * labeled alternative in {@link CParser#postfix_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitDecrement(CParser.DecrementContext ctx);
	/**
	 * Visit a parse tree produced by the {@code increment}
	 * labeled alternative in {@link CParser#postfix_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitIncrement(CParser.IncrementContext ctx);
	/**
	 * Visit a parse tree produced by the {@code primary}
	 * labeled alternative in {@link CParser#postfix_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitPrimary(CParser.PrimaryContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#argument_expression_list}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitArgument_expression_list(CParser.Argument_expression_listContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#unary_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitUnary_expression(CParser.Unary_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#unary_operator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitUnary_operator(CParser.Unary_operatorContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#cast_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitCast_expression(CParser.Cast_expressionContext ctx);
	/**
	 * Visit a parse tree produced by the {@code multiplicacao_divisao}
	 * labeled alternative in {@link CParser#multiplicative_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitMultiplicacao_divisao(CParser.Multiplicacao_divisaoContext ctx);
	/**
	 * Visit a parse tree produced by the {@code modulo}
	 * labeled alternative in {@link CParser#multiplicative_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitModulo(CParser.ModuloContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#additive_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitAdditive_expression(CParser.Additive_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#relational_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitRelational_expression(CParser.Relational_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#equality_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitEquality_expression(CParser.Equality_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#logical_AND_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitLogical_AND_expression(CParser.Logical_AND_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#logical_OR_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitLogical_OR_expression(CParser.Logical_OR_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#conditional_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitConditional_expression(CParser.Conditional_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#assignment_expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitAssignment_expression(CParser.Assignment_expressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#assignment_operator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitAssignment_operator(CParser.Assignment_operatorContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#expression}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitExpression(CParser.ExpressionContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#declaration}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitDeclaration(CParser.DeclarationContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#init_declarator_list}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitInit_declarator_list(CParser.Init_declarator_listContext ctx);
	/**
	 * Visit a parse tree produced by the {@code non_initialized_declarator}
	 * labeled alternative in {@link CParser#init_declarator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitNon_initialized_declarator(CParser.Non_initialized_declaratorContext ctx);
	/**
	 * Visit a parse tree produced by the {@code initialized_declarator}
	 * labeled alternative in {@link CParser#init_declarator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitInitialized_declarator(CParser.Initialized_declaratorContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#type_specifier}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitType_specifier(CParser.Type_specifierContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#struct_specifier}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitStruct_specifier(CParser.Struct_specifierContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#struct_declaration}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitStruct_declaration(CParser.Struct_declarationContext ctx);
	/**
	 * Visit a parse tree produced by the {@code simple_declarator}
	 * labeled alternative in {@link CParser#declarator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitSimple_declarator(CParser.Simple_declaratorContext ctx);
	/**
	 * Visit a parse tree produced by the {@code function_declarator}
	 * labeled alternative in {@link CParser#declarator}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitFunction_declarator(CParser.Function_declaratorContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#parameter_list}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitParameter_list(CParser.Parameter_listContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#parameter_declaration}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitParameter_declaration(CParser.Parameter_declarationContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitStatement(CParser.StatementContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#compound_statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitCompound_statement(CParser.Compound_statementContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#block_item}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitBlock_item(CParser.Block_itemContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#expression_statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitExpression_statement(CParser.Expression_statementContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#selection_statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitSelection_statement(CParser.Selection_statementContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#iteration_statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitIteration_statement(CParser.Iteration_statementContext ctx);
	/**
	 * Visit a parse tree produced by {@link CParser#jump_statement}.
	 * @param ctx the parse tree
	 * @return the visitor result
	 */
	T visitJump_statement(CParser.Jump_statementContext ctx);
}