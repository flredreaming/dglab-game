class RoomError(Exception):
    def __init__(self, message: str) -> None:
        self.message = message
        super().__init__(message)


def format_validation_errors(errors: list) -> str:
    messages = []
    for error in errors:
        location = ".".join(str(part) for part in error.get("loc", []) if part != "body")
        message = error.get("msg", "validation error")
        if location:
            messages.append(f"{location}: {message}")
        else:
            messages.append(message)
    return "; ".join(messages)
