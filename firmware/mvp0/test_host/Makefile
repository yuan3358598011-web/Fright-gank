CXX = g++
CXXFLAGS = -std=c++17 -Wall -Wextra -Werror -DMVP0_CO_LOCATED=1 -DMVP0_HOST_BUILD=1 -I../include

SRC = test_main.cpp \
      ../src/protocol/holotag_v21.cpp \
      ../src/protocol/gearlink_proto.cpp \
      ../src/protocol/tactical_hud_40b.cpp \
      ../src/blaster/blaster_controller.cpp \
      ../src/hitrig/hitrig_controller.cpp

all: test_runner

test_runner: $(SRC) mock_hal.hpp
	$(CXX) $(CXXFLAGS) $(SRC) -o test_runner

test: test_runner
	./test_runner

golden: test_runner
	mkdir -p ../protocol
	./test_runner --export-golden ../protocol/golden_vectors.json

clean:
	rm -f test_runner ../protocol/golden_vectors.json

.PHONY: all test golden clean
