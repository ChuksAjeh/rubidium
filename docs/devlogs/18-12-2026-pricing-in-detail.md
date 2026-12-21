## Devlog - 18-12-2026 - Pricing in detail

### Learnings - Ownership and Borrowing:

The `Price` class contains two static methods:
- `parse` - Reads text bytes from a buffer and a returns a long - the scaled price or a negative value, indicating an error.
- `format` - Takes a long and writes text bytes into the shared buffer returning how many were written.

both of these use a byte array that serves as our buffer. this will contain the price that we get from the execution report.

As I was trying to understand how we interact with the buffer I began to understand the relationship the inbound/outbound buffer has with the data. 

For arguments in Java it is Pass-By-Value (PBV). This means a copy of the data is passed as an argument for use in the scope of the method. However we are passing on obj reference of the byte array thus we are sharing the byte array with the original object passing the data. Because we still have access to the original data, these methods are borrowing, for the scope of the call, I was reminded of the concept of ownership of the data in a similar manner that is found in C++/Rust.

In our case `parse` borrows to read, but `format` borrows to write. We could enforce in Java but there would be costs. e.g. DirectBuffer is a wrapper object.

### Next Steps:
N/a - just learned a little bit about data lifecyle and owenership.