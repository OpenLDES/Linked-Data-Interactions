package org.openldes.ldio.pipeline.web;

import org.openldes.ldio.pipeline.exception.*;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@ControllerAdvice
public class PipelineExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(value = {PipelineAlreadyExistsException.class, InvalidPipelineNameException.class,
			InvalidComponentException.class, LdiAdapterMissingException.class, ConfigPropertyMissingException.class,
			PipelineInitialisationException.class, PipelineParameterException.class, InvalidPipelineTemplateException.class})
	public ResponseEntity<Object> handleConflict(RuntimeException ex, WebRequest request) {
		return handleExceptionInternal(ex, ex.getMessage(), new HttpHeaders(), HttpStatus.BAD_REQUEST, request);
	}

	@ExceptionHandler(value = {PipelineDoesNotExistException.class, PipelineTemplateDoesNotExistException.class})
	public ResponseEntity<Object> handleNotFound(RuntimeException ex, WebRequest request) {
		return handleExceptionInternal(ex, ex.getMessage(), new HttpHeaders(), HttpStatus.NOT_FOUND, request);
	}

	@ExceptionHandler(value = {PipelineTemplateAlreadyExistsException.class, PipelineTemplateInUseException.class})
	public ResponseEntity<Object> handleTemplateConflict(RuntimeException ex, WebRequest request) {
		return handleExceptionInternal(ex, ex.getMessage(), new HttpHeaders(), HttpStatus.CONFLICT, request);
	}
}
